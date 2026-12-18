package com.nextview.pdfviewer;

import android.content.Context;
import android.content.SharedPreferences;

import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x509.BasicConstraints;
import org.bouncycastle.asn1.x509.ExtendedKeyUsage;
import org.bouncycastle.asn1.x509.Extension;
import org.bouncycastle.asn1.x509.GeneralName;
import org.bouncycastle.asn1.x509.GeneralNames;
import org.bouncycastle.asn1.x509.KeyPurposeId;
import org.bouncycastle.asn1.x509.KeyUsage;
import org.bouncycastle.cert.X509CertificateHolder;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.operator.ContentSigner;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.math.BigInteger;
import java.net.InetAddress;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.util.Date;
import java.util.Locale;
import java.util.UUID;

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLServerSocketFactory;

/** Per-install private CA and an IP-bound HTTPS certificate for the CMS. */
final class CmsTlsIdentity {
    private static final String PREFS = "cms_library";
    private static final String CA_ID_KEY = "cms_tls_ca_id";
    private static final String STORE_PASSWORD_KEY = "cms_tls_store_password";
    private static final String CA_ALIAS = "cms-root";
    private static final String SERVER_ALIAS = "cms-server";
    private static final long TEN_YEARS_MS = 10L * 365L * 24L * 60L * 60L * 1000L;
    private static final long ONE_YEAR_MS = 365L * 24L * 60L * 60L * 1000L;

    private final Context context;
    private final SharedPreferences preferences;
    private final char[] storePassword;
    private final BouncyCastleProvider bcProvider;
    private KeyPair caKeyPair;
    private X509Certificate caCertificate;

    CmsTlsIdentity(Context source) throws Exception {
        context = source.getApplicationContext();
        preferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        // Android already registers an older provider named "BC". Use this
        // bundled instance directly so certificate operations do not resolve
        // to the platform's incompatible implementation.
        bcProvider = new BouncyCastleProvider();
        String password = preferences.getString(STORE_PASSWORD_KEY, null);
        if (password == null || password.length() < 24) {
            password = UUID.randomUUID().toString() + UUID.randomUUID();
            preferences.edit().putString(STORE_PASSWORD_KEY, password).apply();
        }
        storePassword = password.toCharArray();
        loadOrCreateCa();
    }

    synchronized SSLServerSocketFactory createServerSocketFactory(String hostIp) throws Exception {
        String ip = InetAddress.getByName(hostIp).getHostAddress();
        KeyPair serverKeyPair = createKeyPair();
        X509Certificate serverCertificate = createServerCertificate(ip, serverKeyPair);

        KeyStore keyStore = KeyStore.getInstance("PKCS12", bcProvider);
        keyStore.load(null, storePassword);
        keyStore.setKeyEntry(SERVER_ALIAS, serverKeyPair.getPrivate(), storePassword,
                new java.security.cert.Certificate[]{serverCertificate, caCertificate});
        KeyManagerFactory keyManagerFactory = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        keyManagerFactory.init(keyStore, storePassword);
        SSLContext sslContext = SSLContext.getInstance("TLS");
        sslContext.init(keyManagerFactory.getKeyManagers(), null, new SecureRandom());
        return sslContext.getServerSocketFactory();
    }

    synchronized byte[] getCaCertificateBytes() throws Exception {
        return caCertificate.getEncoded();
    }

    synchronized String getCaFingerprint() throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(caCertificate.getEncoded());
        StringBuilder result = new StringBuilder();
        for (byte value : digest) {
            if (result.length() > 0) result.append(':');
            result.append(String.format(Locale.US, "%02X", value & 0xff));
        }
        return result.toString();
    }

    private void loadOrCreateCa() throws Exception {
        File caFile = new File(context.getFilesDir(), "cms-tls-ca.p12");
        if (caFile.isFile()) {
            try (FileInputStream input = new FileInputStream(caFile)) {
                KeyStore store = KeyStore.getInstance("PKCS12", bcProvider);
                store.load(input, storePassword);
                java.security.Key key = store.getKey(CA_ALIAS, storePassword);
                java.security.cert.Certificate certificate = store.getCertificate(CA_ALIAS);
                if (key instanceof java.security.PrivateKey && certificate instanceof X509Certificate) {
                    caKeyPair = new KeyPair(certificate.getPublicKey(), (java.security.PrivateKey) key);
                    caCertificate = (X509Certificate) certificate;
                    caCertificate.checkValidity(new Date());
                    return;
                }
            } catch (Exception ignored) {
                // Replace an incomplete store; CMS can still start without HTTPS.
            }
        }

        String caId = preferences.getString(CA_ID_KEY, null);
        if (caId == null || caId.isEmpty()) {
            caId = UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.US);
            preferences.edit().putString(CA_ID_KEY, caId).apply();
        }
        caKeyPair = createKeyPair();
        caCertificate = createCaCertificate(caId, caKeyPair);

        KeyStore store = KeyStore.getInstance("PKCS12", bcProvider);
        store.load(null, storePassword);
        store.setKeyEntry(CA_ALIAS, caKeyPair.getPrivate(), storePassword,
                new java.security.cert.Certificate[]{caCertificate});
        File temporary = new File(context.getFilesDir(), "cms-tls-ca.p12.tmp");
        File destination = new File(context.getFilesDir(), "cms-tls-ca.p12");
        try (FileOutputStream output = new FileOutputStream(temporary)) {
            store.store(output, storePassword);
            output.getFD().sync();
        }
        if (!temporary.renameTo(destination)) {
            temporary.delete();
            throw new java.io.IOException("Could not save the local CMS certificate authority.");
        }
    }

    private KeyPair createKeyPair() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048, new SecureRandom());
        return generator.generateKeyPair();
    }

    private X509Certificate createCaCertificate(String id, KeyPair pair) throws Exception {
        X500Name subject = new X500Name("CN=NV PDF Viewer Local CMS CA " + id + ", OU=Local Device");
        Date notBefore = new Date(System.currentTimeMillis() - 60_000L);
        Date notAfter = new Date(System.currentTimeMillis() + TEN_YEARS_MS);
        JcaX509v3CertificateBuilder builder = new JcaX509v3CertificateBuilder(
                subject, serial(), notBefore, notAfter, subject, pair.getPublic());
        builder.addExtension(Extension.basicConstraints, true, new BasicConstraints(1));
        builder.addExtension(Extension.keyUsage, true,
                new KeyUsage(KeyUsage.keyCertSign | KeyUsage.cRLSign));
        return convert(builder.build(signer(pair)));
    }

    private X509Certificate createServerCertificate(String ip, KeyPair pair) throws Exception {
        // Keep the issuer's DER-encoded distinguished name byte-for-byte
        // aligned with the CA subject. Re-parsing getName() can reverse RDN
        // order and make Chrome reject the otherwise correctly signed chain.
        X500Name issuer = X500Name.getInstance(caCertificate.getSubjectX500Principal().getEncoded());
        X500Name subject = new X500Name("CN=NV PDF Viewer CMS " + ip.replace(':', '-'));
        Date notBefore = new Date(System.currentTimeMillis() - 60_000L);
        Date notAfter = new Date(System.currentTimeMillis() + ONE_YEAR_MS);
        JcaX509v3CertificateBuilder builder = new JcaX509v3CertificateBuilder(
                issuer, serial(), notBefore, notAfter, subject, pair.getPublic());
        builder.addExtension(Extension.basicConstraints, true, new BasicConstraints(false));
        builder.addExtension(Extension.keyUsage, true,
                new KeyUsage(KeyUsage.digitalSignature | KeyUsage.keyEncipherment));
        builder.addExtension(Extension.extendedKeyUsage, false,
                new ExtendedKeyUsage(KeyPurposeId.id_kp_serverAuth));
        builder.addExtension(Extension.subjectAlternativeName, false,
                new GeneralNames(new GeneralName(GeneralName.iPAddress, ip)));
        return convert(builder.build(signer(caKeyPair)));
    }

    private ContentSigner signer(KeyPair pair) throws Exception {
        return new JcaContentSignerBuilder("SHA256withRSA")
                .setProvider(bcProvider)
                .build(pair.getPrivate());
    }

    private X509Certificate convert(X509CertificateHolder holder) throws Exception {
        return new JcaX509CertificateConverter().setProvider(bcProvider).getCertificate(holder);
    }

    private BigInteger serial() {
        BigInteger value = new BigInteger(160, new SecureRandom());
        return value.signum() == 0 ? BigInteger.ONE : value;
    }
}
