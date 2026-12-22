# NV TV Control / NVPDF Viewer — Tutorial Video Script & Storyboard

> **Purpose:** Is file ko video editor / AI video tool mein use karke final tutorial video banani hai.
> Saare UI labels is project ke actual `cms.html` se verify kiye gaye hain — video mein **jo screen par dikh raha hai wahi** bolna hai, kuch invent nahi karna.

---

## A. Video metadata

**Title options (choose one):
1. `NV TV Control CMS — Complete Tutorial (Hindi/Hinglish)`
2. `NVPDF Viewer TV Control — Shuru se Final Tak Kaise Use Karein`
3. `Android TV Par PDF + Ads + Screen Share — CMS Tutorial`

**Thumbnail text (neutral, no password/IP):**
- `NV TV Control — Complete CMS Tutorial`
- ya `TV Control CMS | Step-by-Step Tutorial`

**Format:** 16:9 horizontal, 1080p, clear Hindi/Hinglish narration, light background music, numbered chapter titles + Hindi captions on screen.

**Narrator rules:**
- "Aap" se samjhao. Slow, clear, friendly.
- Har technical term ke baad 1 line mein aasaan arth.
- Password kabhi show/type/read na karein — field mask/blur karein.
- Real TV IP ko blur karein; narration mein "apne TV ka current IP" kahen. Agar example IP bolna hi pade to clearly "example" bolkar placeholder use karein (e.g. `192.168.1.50 — yeh sirf example hai`).

---

## B. Global privacy rules (har shot par apply)

1. Login password field **hamesha masked/blurred** — type karte waqt screen cut karein ya blur karein.
2. Narration line (exact): *"Login password ke liye apne system administrator se puchhein. Suraksha ke liye password video mein nahi dikhaya jayega."*
3. TV ka real IP address screen par aaye to blur karein.
4. Customer files, tokens, certificates ki private details na dikhayein.
5. Jo feature live demo na ho sake, usse "setup/availability par nirbhar" kahkar samjhao — fake success shot mat banao.
6. UI labels app version ke hisaab se thode badal sakte hain — **real screen follow karein**.

---

## C. Chapter list & timecodes (target ~30 min)

| # | Chapter | Timecode |
|---|---------|----------|
| 1 | Introduction | 00:00 – 02:00 |
| 2 | TV par APK install karna | 02:00 – 05:30 |
| 3 | PC/Mobile se CMS kholna | 05:30 – 09:00 |
| 4 | HTTPS certificate & PC screen share ki taiyari | 09:00 – 13:00 |
| 5 | CMS dashboard & TV selection | 13:00 – 15:30 |
| 6 | TV status, health & playback errors | 15:30 – 18:00 |
| 7 | Ads playback controls | 18:00 – 23:00 |
| 8 | Published screen designer | 23:00 – 30:00 |
| 9 | Live screen sharing (PC + phone) | 30:00 – 36:00 |
| 10 | TV storage | 36:00 – 39:00 |
| 11 | Settings/header controls | 39:00 – 40:30 |
| 12 | Mobile CMS & responsive use | 40:30 – 42:30 |
| 13 | Troubleshooting | 42:30 – 48:00 |
| 14 | Wrap-up checklist | 48:00 – 50:00 |

---

# CHAPTER 1 — INTRODUCTION (00:00–02:00)

**Purpose:** Viewer ko batana ki app kya karti hai aur CMS kaise kaam karta hai.

**Shots:**
- Shot 1.1 (0:00–0:20): TV par app ka home screen + CMS ka dashboard side-by-side (ya quick cuts).
- Shot 1.2 (0:20–1:00): TV par Ads/PDF chalte hue; PC browser mein CMS.
- Shot 1.3 (1:00–1:40): Network diagram jaisa simple graphic — TV, PC, phone ek hi Wi-Fi par.
- Shot 1.4 (1:40–2:00): Chapter title card "Chapter 1 — Introduction".

**Narration (Hinglish):**
> "Namaste! Is video mein hum NV TV Control seekhenge — ek Android TV app jo aapki TV par PDF, images, videos aur ads chalati hai, aur ek browser CMS jo aap TV ko door se control kar sakte hain.
>
> Basic baat samajh lijiye: TV par app chalta hai. CMS ek chhota sa web page hai jo aapke computer ya phone ke browser mein khulta hai — aur woh TV ke saath aapke local Wi-Fi network ke through baat karta hai.
>
> Isliye ek zaroori shart hai: TV, aapka PC aur aapka phone — teeno ek hi network par hone chahiye. Agar aapke paas kai TVs hain, toh CMS se aap ek saath ya alag-alag TVs par commands bhej sakte hain.
>
> Chaliye shuru karte hain."

**Captions:** `TV app chalata hai` · `CMS browser mein khulta hai` · `Sab ek hi Wi-Fi par`

---

# CHAPTER 2 — TV PAR APK INSTALL KARNA (02:00–05:30)

**Purpose:** APK install aur app ko network par laana.

**Shots:**
- Shot 2.1 (2:00–2:30): APK file ka source — "sirf admin/bharosemand source se APK lein".
- Shot 2.2 (2:30–4:00): **Live TV recording** — TV ke file manager/USB se APK kholna, Android prompts ("Install unknown apps" type permission) follow karna.
- Shot 2.3 (4:00–4:40): Install ke baad app kholna; TV network settings mein Wi-Fi/Ethernet check.
- Shot 2.4 (4:40–5:30): App ke andar ya TV settings se current local IP dikhana (jo option real device par ho wahi).

**Narration:**
> "Pehle APK install karte hain. APK file sirf apne administrator ya bharosemand source se lein — random website se APK install na karein.
>
> Ab TV par jaaiye. APK file ko TV ke file manager se kholein — ya USB/pendrive ke through. Android TV kuch TVs mein 'Install unknown apps' jaise permission maangega — iska matlab hai ki aap is app ko install kar rahe hain. Sirf tab allow karein jab file aapke paas trusted source se ho.
>
> Install hone ke baad app kholein. Ab check karein ki TV internet/Wi-Fi se connected hai — TV ke Settings mein Network ya Wi-Fi section dekhein.
>
> CMS ke liye humein TV ka local IP chahiye hoga. IP ka matlab hai TV ka network par address — jaise 192.168.x.x format. App ke andar ya TV network settings mein current IP dikh sakta hai. Is video mein hum IP ko blur karenge — aap apne TV par jo IP dikh raha hai wahi use karein."

**Captions:** `APK sirf trusted source se` · `Unknown apps permission = trusted file ke liye hi allow` · `TV Wi-Fi/Ethernet connected check karein` · `IP = TV ka network address`

**Savdhani (on-screen note):** "TV model ke hisaab se install menu ke naam badal sakte hain."

---

# CHAPTER 3 — PC/MOBILE SE CMS KHOLNA (05:30–09:00)

**Purpose:** Browser se CMS open karna, login, mobile view, basic troubleshooting.

**Shots:**
- Shot 3.1 (5:30–6:10): PC browser address bar — `http://<TV-IP>:8081` type karna (IP blur).
- Shot 3.2 (6:10–6:50): Login page — QR code, "Enter password" field (masked), "Sign in".
- Shot 3.3 (6:50–7:20): Dashboard khulna.
- Shot 3.4 (7:20–8:00): Mobile phone browser se same URL kholna — responsive layout.
- Shot 3.5 (8:00–8:40): Troubleshooting quick cuts — app band, galat IP, alag network.
- Shot 3.6 (8:40–9:00): Logout demo.

**Narration:**
> "Ab PC ka browser kholein. Address bar mein TV ka IP likhein, colon ke baad port 8081 — matlab http://TV-ka-IP:8081. Yad rakhein, IP apna khud ka use karein; yeh video mein jo dikh raha hai woh example hai.
>
> Page khulne par aapko login screen milega — 'Sign in to manage this TV and connected TVs.' Password ke liye apne system administrator se puchhein. Suraksha ke liye password video mein nahi dikhaya jayega — field masked rahega.
>
> Sign in karte hi dashboard khul jayega — 'NV TV Control'.
>
> Mobile par bhi same kaam: phone aur TV ek hi Wi-Fi par hone chahiye, phir browser mein wahi address kholein. Layout chhota ho jayega par saare controls milte hain.
>
> Agar page na khule, toh ye check karein: TV app chal raha hai ya nahi, IP sahi hai ya nahi, PC aur TV same network par hain ya nahi. Guest Wi-Fi ya router ka client isolation isko block kar sakta hai.
>
> Kaam khatam hone par Logout zaroor karein — khaas kar shared computer par."

**Captions:** `http://TV-IP:8081` · `Password admin se` · `Same Wi-Fi zaroori` · `Kaam ke baad Logout`

---

# CHAPTER 4 — HTTPS CERTIFICATE & PC SCREEN SHARE KI TAIYARI (09:00–13:00)

**Purpose:** PC screen share ke liye secure (HTTPS) setup.

**Shots:**
- Shot 4.1 (9:00–9:30): Login page par "One-time secure setup for PC screen sharing" section — teen steps.
- Shot 4.2 (9:30–10:00): "Download certificate" link click → `.crt` file download.
- Shot 4.3 (10:00–11:30): **Windows demo:** `.crt` open → Certificate Import Wizard → Current User → "Trusted Root Certification Authorities" → Finish.
- Shot 4.4 (11:30–12:00): Chrome ke saare windows band karke reopen; secure link "Open secure CMS" se CMS kholna.
- Shot 4.5 (12:00–12:40): HTTPS warning aaye to kya na karein — bypass mat karein.
- Shot 4.6 (12:40–13:00): Note — certificate public hai, private key TV ke andar rehti hai.

**Narration:**
> "PC screen share ke liye ek one-time secure setup chahiye. Login page par 'One-time secure setup for PC screen sharing' section dikhega — iske teen steps hain.
>
> Step 1: 'Download certificate' par click karein — is TV ka certificate file download hogi.
>
> Step 2: Downloaded file ko open karein. Certificate wizard mein 'Current User' choose karein, phir certificate ko 'Trusted Root Certification Authorities' mein place karein aur finish karein. Isse aapka PC is TV ke secure connection ko trust karega.
>
> Step 3: Chrome ke saare windows band karke Chrome ko dobara kholein — certificate tabhi apply hota hai. Phir 'Open secure CMS' link se secure address kholein.
>
> Agar Chrome privacy warning aaye, toh use bypass na karein. Pehle check karein ki certificate isi TV se download hui thi aur sahi trust store mein gayi. Warning bani rahe to yahin ruk kar setup dobara check karein.
>
> Ek baat yaad rakhein: yeh certificate public certificate hai — asli private key TV ke andar hi rehti hai, kabhi export ya share nahi hoti.
>
> Phone par screen share ke liye yeh certificate setup nahi chahiye — wahan native app ka alag flow hai."

**Captions:** `Download → Install → Restart Chrome` · `Warning bypass NAHI` · `Private key TV ke andar`

---

# CHAPTER 5 — CMS DASHBOARD & TV SELECTION (13:00–15:30)

**Purpose:** Device list, selection, aur rule samjhana.

**Shots:**
- Shot 5.1 (13:00–13:40): "Choose the TVs to update" panel — device cards, online status.
- Shot 5.2 (13:40–14:20): Ek TV tick karna; phir multiple TVs tick karna.
- Shot 5.3 (14:20–14:50): "Refresh list", "Select all connected", "Clear selection" — teeno demo.
- Shot 5.4 (14:50–15:10): "Rename" aur per-device code field (masked) dikhana.
- Shot 5.5 (15:10–15:30): Rule card — "har action selected TVs par apply hota hai".

**Narration:**
> "Dashboard ke sabse upar 'Choose the TVs to update' panel hai. Yahan aapko network par connected TVs ki list dikhti hai — online TVs pehchan sakte hain.
>
> Har TV ke card par checkbox hai. Ek TV select karne ke liye tick karein. Agar aapko kai TVs par same kaam karna hai, toh un sabko tick kar sakte hain — jaise store mein 4 displays hain.
>
> Toolbar mein teen buttons hain: 'Refresh list' — agar nayi TV add hui ho ya list stale lage; 'Select all connected' — saari online TVs ek saath select karne ke liye; aur 'Clear selection' — sab untick karne ke liye.
>
> Har card par 'Rename' se TV ko apna naam de sakte hain — jaise 'Reception TV' ya 'Menu Board'. Card ke andar ek code field bhi hota hai jo masked rehta hai — yeh us TV ka apna access code hai.
>
> Sabse important baat: is page ke neeche jo bhi action hai — Ads, screen design, sharing — woh **selected TVs par hi** apply hota hai. Isliye action bhejne se pehle hamesha check karein ki sahi TV tick hai. Bina zaroorat 'Select all connected' mat dabaiye."

**Captions:** `Tick = target TV` · `Refresh / Select all / Clear` · `Action sirf selected TVs par`

---

# CHAPTER 6 — TV STATUS, HEALTH & PLAYBACK ERRORS (15:30–18:00)

**Purpose:** Status summary, health panel, live preview.

**Shots:**
- Shot 6.1 (15:30–16:00): "TV status at a glance" — Selected TVs, Playing, Ads playing, Last action cards.
- Shot 6.2 (16:00–16:40): "TV health & playback errors" panel — App version, Storage free/total, Last seen, recent errors.
- Shot 6.3 (16:40–17:20): Device card par "LIVE" button → live preview overlay → "Stop live session" / "Close preview".
- Shot 6.4 (17:20–18:00): Error entry ko copy/interpret karna (safe tareeka).

**Narration:**
> "'TV status at a glance' panel aapko ek nazar mein batata hai kya chal raha hai — kitni TVs selected hain, kaunsi play kar rahi hain, Ads chal rahe hain ya nahi, aur last action kya tha.
>
> Niche 'TV health & playback errors' panel hai. Har selected TV ka card dikhta hai — app version, storage kitna free hai total mein se, aur last seen kab tha. Agar TV par koi playback error aaya hai, toh yahan recent errors ki list milegi — time ke saath. Error ko samajhne ke liye us text ko copy kar sakte hain aur support ko bhej sakte hain.
>
> Ek aur useful cheez: har device card par 'LIVE' button hota hai. Isse aap TV ki screen ka live preview dekh sakte hain — browser mein hi. Preview khulne par 'Stop live session' se capture band kar sakte hain, ya 'Close preview' se bas window chhupa sakte hain.
>
> Yaad rakhein — preview dekhne ke liye TV aur PC same network par hone chahiye."

**Captions:** `Status cards` · `Health = version/storage/errors` · `LIVE = preview, Stop live session = band`

---

# CHAPTER 7 — ADS PLAYBACK CONTROLS (18:00–23:00)

**Purpose:** Ads panel ke har button ka live demo.

**Shots (har button ke baad TV par result dikhana):**
- Shot 7.1 (18:00–18:30): "Ads playback" panel overview — "USB Ads are preferred when present."
- Shot 7.2 (18:30–19:00): "Scan Ads" → TV par rescan.
- Shot 7.3 (19:00–19:30): "Start loop" → Ads playlist chalna.
- Shot 7.4 (19:30–20:00): "Previous ad" / "Next ad".
- Shot 7.5 (20:00–20:20): "Rotate Ads 0°" — degrees badalna.
- Shot 7.6 (20:20–20:40): "Stop Ads".
- Shot 7.7 (20:40–21:00): "Video −10s" / "Video +10s".
- Shot 7.8 (21:00–21:40): Duration field (1–3600) + "Set Ads duration".
- Shot 7.9 (21:40–22:20): File picker + "Upload Ads" → progress bar → result.
- Shot 7.10 (22:20–22:50): "Clear CMS Ads" — pehle warning, phir confirm dialog.
- Shot 7.11 (22:50–23:00): USB `Ads` folder wali baat + summary card.

**Narration:**
> "Ab 'Ads playback' panel — yahan se aap TV par chalne wale ads control karte hain. Panel mein likha hai: USB Ads preferred hain; CMS uploads har selected TV par copy hote hain.
>
> 'Scan Ads' — TV ko Ads media dobara scan karne ko kehta hai. Agar aapne pendrive mein nayi files daali hain, pehle yeh dabayein.
>
> 'Start loop' — Ads playlist ko chalana ya loop mein rakhna. 'Previous ad' aur 'Next ad' se aap ads ke beech jump kar sakte hain.
>
> 'Rotate Ads' button par degrees dikhta hai — jaise 0°, 90°, 180°, 270°. Har click par rotation badalta hai — TV par content ghoomta dikhega.
>
> 'Stop Ads' se ads band ho jaate hain. 'Video −10s' aur 'Video +10s' se video ko peeche ya aage 10 second seek kiya ja sakta hai.
>
> Image ya PDF ads ke liye duration set karna hota hai — field mein seconds likhein (1 se 3600 tak) aur 'Set Ads duration' dabayein. Kitni der ek image/PDF rahegi yahi decide karega.
>
> Nayi ads upload karne ke liye file choose karein — PDF, images ya videos — aur 'Upload Ads' dabayein. Progress bar dikhega aur upload har selected TV par copy hoga.
>
> 'Clear CMS Ads' ek warning ke saath aata hai — yeh sirf CMS se upload hui ads files clear karta hai. Isse pehle confirm zaroor karein ki sahi TVs selected hain. Yeh USB ya manually daali files delete nahi karta.
>
> Ek tip: agar pendrive use kar rahe hain toh uski root mein 'Ads' naam ka folder banayein aur files usme daalein — woh priority milti hai."

**Captions:** `Scan → Start loop → control` · `Rotate = degrees badalte hain` · `Duration seconds mein` · `Upload = selected TVs par copy` · `Clear CMS Ads = sirf CMS uploads`

---

# CHAPTER 8 — PUBLISHED SCREEN DESIGNER (23:00–30:00)

**Purpose:** Screen layout banana, sections, ticker, publish.

**Shots:**
- Shot 8.1 (23:00–23:40): "Design your TV screen" panel — preview canvas + section cards.
- Shot 8.2 (23:40–24:20): "Add section" → section card; types: Empty, Images / videos, Website, YouTube, Live screen share.
- Shot 8.3 (24:20–25:00): Drag to move, corner se resize; Left/Top/Width/Height % fields.
- Shot 8.4 (25:00–25:40): Media section — files choose → "Upload to selected TVs" → playlist count → publish ke baad TV par result.
- Shot 8.5 (25:40–26:10): Per-section live controls — Previous ad, Next ad, Set img duration + Apply duration, Video −10s/+10s.
- Shot 8.6 (26:10–26:50): Website/YouTube section — URL bharna, TV par result (internet/WebView par nirbhar).
- Shot 8.7 (26:50–27:20): "Equalize sections" aur "Rotate all 90°" (0/90/180/270).
- Shot 8.8 (27:20–28:20): Ticker settings — Show ticker, Position, Message, Text size 12–72, Scroll time 6–60, colors, Stop animation (static), Bold — live preview mein effect.
- Shot 8.9 (28:20–28:50): "Publish screen" → success message → TV par actual layout.
- Shot 8.10 (28:50–29:20): "Start screen" / "Stop screen".
- Shot 8.11 (29:20–29:50): "Clear publish + play Ads" — warning ke saath.
- Shot 8.12 (29:50–30:00): Draft vs published rule card.

**Narration:**
> "Ab sabse powerful feature — 'Design your TV screen'. Yahan aap TV ki screen ka custom layout bana sakte hain — jaise ek TV par video, ek par website, ek par ticker.
>
> Upar preview canvas hai — 16:9 TV screen ka shape. Neeche section cards hain. 'Add section' se naya section add hota hai. Har section ka 'Content' type hota hai: Empty, Images / videos, Website, YouTube, ya Live screen share.
>
> Section ko move karne ke liye drag karein; size badalne ke liye lower corner se drag karein. Precise control ke liye har section mein Left %, Top %, Width %, Height % fields hain — yeh percentage screen ke hisaab se hain.
>
> 'Images / videos' type mein aap files choose karke 'Upload to selected TVs' dabate hain — files har selected TV par copy hoti hain. Upload ke baad playlist count dikhta hai. Is section ke live controls bhi hain — Previous ad, Next ad, image duration set karna, aur video seek.
>
> 'Website' ya 'YouTube' section mein 'Content URL' mein link bharein — result TV par tabhi dikhega jab TV ko internet aur WebView support mile.
>
> 'Equalize sections' saare boxes ko barabar size mein laata hai. 'Rotate all' se poora layout 90 degree ke steps mein ghoomta hai — 0, 90, 180, 270.
>
> Ab ticker — neeche 'Ticker settings'. 'Show ticker' on karein toh ek text bar screen ke top ya bottom par aata hai. Position choose karein, Message likhein, Text size 12 se 72 tak, Scroll time 6 se 60 seconds, text aur background color choose karein. 'Stop animation (static)' tick karne par text center mein fixed rahega — warna woh scroll hota hai. 'Bold text' se text mota hota hai. Ticker on hone par sections uske liye jagah chhod dete hain — preview mein yeh dikhta hai.
>
> Sabse zaroori step: 'Publish screen'. Jab tak aap publish nahi karte, changes sirf browser ke draft mein rehte hain — TV par apply nahi hote. Publish karne ke baad hi selected TVs par layout jayega — success ya failure message ke saath TV par verify karein.
>
> 'Start screen' published layout dikhata hai, 'Stop screen' band karta hai. 'Clear publish + play Ads' published layout hata kar wapas Ads playback par laata hai — isse pehle target TVs zaroor check karein."

**Captions:** `Drag = move, corner = resize` · `% fields = exact position` · `Upload → Publish → TV par verify` · `Draft ≠ Published` · `Ticker on = sections adjust`

---

# CHAPTER 9 — LIVE SCREEN SHARING (30:00–36:00)

**Purpose:** PC aur phone screen share.

**Shots — PC:**
- Shot 9.1 (30:00–30:30): "Share a live screen" panel — "Share PC screen".
- Shot 9.2 (30:30–31:10): HTTPS CMS par button → browser screen picker → Share.
- Shot 9.3 (31:10–31:40): TV par live image verify; "Stop sharing".
- Shot 9.4 (31:40–32:00): Note — share save nahi hota, reboot ke baad resume nahi hota.

**Shots — Phone:**
- Shot 9.5 (32:00–32:40): Phone browser se CMS (password masked) → TV tick → "Share phone screen".
- Shot 9.6 (32:40–33:20): "Open NVPDF phone sharing" link → NVPDF app → Android screen-capture permission → Allow.
- Shot 9.7 (33:20–33:50): Live stream TV par; stop via CMS ya phone notification.
- Shot 9.8 (33:50–34:10): Setup link one-time/short-lived note.
- Shot 9.9 (34:10–36:00): Recap + common mistakes.

**Narration:**
> "'Share a live screen' panel se aap apni computer ya phone ki screen live TV par dikha sakte hain.
>
> PC ke liye: pehle CMS secure (HTTPS) address par khula hona chahiye — Chapter 4 wala setup. TV select karke 'Share PC screen' dabayein. Browser aapse screen, window ya tab choose karne ko bolega — Share karein. CMS page khula rakhein aur TV par live image verify karein. Band karne ke liye 'Stop sharing' dabayein.
>
> Yaad rakhein: yeh live stream hota hai — video file ke roop mein save nahi hota, aur TV reboot ke baad khud resume nahi hota.
>
> Phone ke liye: phone mein NVPDF app installed hona chahiye aur phone-TV same network par. Phone browser se CMS kholein — password masked rahega — phir TV tick karke 'Share phone screen' dabayein. Phir 'Open NVPDF phone sharing' link tap karein — app khulega. Android screen-capture permission ka dialog aayega — Allow karein aur aapki phone screen TV par live aa jayegi. Band karne ke liye CMS ka 'Stop sharing' ya phone ki notification use karein.
>
> Phone share browser se nahi, NVPDF app se hota hai. Setup link short-lived aur one-time hota hai — expire ho jaye toh naya setup start karein."

**Captions:** `PC: HTTPS CMS → Share PC screen` · `Phone: app + permission` · `Stop sharing zaroor` · `Link one-time hota hai`

---

# CHAPTER 10 — TV STORAGE (36:00–39:00)

**Purpose:** Storage panel browse/manage.

**Shots:**
- Shot 10.1 (36:00–36:30): "TV storage" collapsed heading click → expand.
- Shot 10.2 (36:30–37:10): Selected TV ka storage card — path, "This TV"/"Selected TV" badge.
- Shot 10.3 (37:10–37:50): Browse folders, "Back", "New folder", file "Upload".
- Shot 10.4 (37:50–38:20): Row actions — Rename, Move, Delete (safe sample par).
- Shot 10.5 (38:20–39:00): "Select all to show this TV only" hint + panel open/closed preference note.

**Narration:**
> "'TV storage' panel default mein collapsed hota hai — heading par click karke expand karein.
>
> Yahan selected TVs ka storage dikhta hai — har TV ka apna card, jisme uska address aur 'This TV' ya 'Selected TV' badge hota hai. Panel ke description mein likha hai: storage selected TVs ka hota hai — agar aapko sirf ek TV ka storage dekhna hai toh 'Select all' karke sirf wahi TV rakhein.
>
> Har card mein aap folders browse kar sakte hain — folder par click karne se andar jaate hain, 'Back' se bahar. 'New folder' se folder ban sakta hai, aur file choose karke 'Upload' se TV par file daal sakte hain.
>
> Har file/folder row par teen actions hain: 'Rename', 'Move' — doosre folder mein le jaane ke liye — aur 'Delete'. Delete se pehle confirm aata hai — isliye sirf disposable sample files par demo karein, real content delete na karein.
>
> Unused uploaded screen media ko storage tools se clean kar sakte hain — lekin hamesha pehle check karein ki woh media kahin use to nahi ho rahi."

**Captions:** `Collapsed → click to expand` · `Browse / New folder / Upload` · `Rename / Move / Delete`

---

# CHAPTER 11 — SETTINGS/HEADER CONTROLS (39:00–40:30)

**Shots:**
- Shot 11.1 (39:00–39:20): Theme toggle ☼/☾ — light/dark.
- Shot 11.2 (39:20–39:50): ↻ "Restart this TV app" — sirf demo TV par; restart ke baad online aane ka wait.
- Shot 11.3 (39:50–40:30): Logout — shared PC par wajah.

**Narration:**
> "Header mein teen chhote controls hain.
>
> Theme toggle — ☼/☾ icon — dark aur light theme ke beech badalta hai. Choice browser mein save rehti hai.
>
> ↻ wala button 'Restart this TV app' hai — isse TV wali app restart hoti hai. Sirf tab use karein jab zaroorat ho — restart ke baad app ko CMS par wapas online aane mein thoda time lagta hai.
>
> Aur 'Logout' — shared computer par kaam khatam hone par zaroor logout karein, taaki koi aur aapke TVs control na kar sake."

---

# CHAPTER 12 — MOBILE CMS & RESPONSIVE USE (40:30–42:30)

**Shots:** Phone portrait recording — device selection, status, Ads controls, screen designer, share controls.

**Narration:**
> "Phone par bhi CMS kaam karta hai — layout responsive hai, matlab chhoti screen ke hisaab se adjust ho jata hai.
>
> Portrait mode mein aapko device selection, status, Ads controls, screen designer aur share controls sab milte hain. Agar buttons chhote lag rahe hon toh phone ko landscape mode mein ghumana ya browser zoom use karna helpful hota hai.
>
> Ek baat: PC screen share ka capture feature sirf computer browser par hota hai — phone par woh option available nahi hota. Phone se aap screen share tabhi kar sakte hain jab NVPDF app installed ho — woh alag flow hai jo Chapter 9 mein cover kiya."

---

# CHAPTER 13 — TROUBLESHOOTING (42:30–48:00)

**Format har problem:** Symptom → Check → Action (on-screen text cards).

**Problems:**
1. **CMS nahi khulta** — TV app running? current IP sahi? port 8081 (HTTP) / 18443 (HTTPS)? same reachable LAN?
2. **TV discovery nahi** — "Refresh list"; guest Wi-Fi/client isolation; router multicast/firewall; known IP se reachability.
3. **Login fail** — password guess/reset NAHI; admin se saved code confirm; app data clear/uninstall se saved layout, credential aur TLS identity reset ho sakti hai — routine fix nahi.
4. **HTTPS warning** — intended TV se certificate download, correct trust store, Chrome fully restart, matching current IP; warning bypass NAHI.
5. **PC screen share insecure context** — HTTPS CMS + trusted certificate zaroori.
6. **Phone link nahi khulta** — app installed/updated? supported links? fresh setup link?
7. **Section media missing** — pehle intended TVs par upload, phir publish; per-TV result check.
8. **USB Ads nahi** — drive mounted? `Ads` folder? supported format? Android All files access?
9. **TV restart ke baad app na chale** — firmware auto-start/Home restrictions; TV model ke hisaab se admin/support se setup.

**Narration (template + key lines):**
> "Ab troubleshooting — har problem ka format simple hai: pehle symptom, phir check, phir action.
>
> CMS nahi khul raha? Check karein: TV app chal raha hai, IP sahi hai, port 8081 ya 18443 use ho raha hai, aur PC-TV same network par hain.
>
> TV list mein nahi dikh rahi? 'Refresh list' dabayein. Guest Wi-Fi ya client isolation check karein — router multicast/firewall bhi block kar sakta hai. Agar TV ka IP pata hai toh direct address se reach ho sakta hai.
>
> Login fail ho raha hai? Password guess ya reset mat kariye — admin se saved code confirm kariye. App data clear ya uninstall karne se saved layout, credentials aur security identity reset ho sakti hai — yeh routine password fix nahi hai.
>
> HTTPS warning? Certificate isi TV se download hui thi, sahi trust store mein gayi, Chrome poora restart hua, aur IP match kar raha hai — tab bhi warning aaye toh bypass na karein.
>
> PC share ka button kaam nahi kar raha? CMS secure HTTPS par hona chahiye trusted certificate ke saath.
>
> Phone link nahi khul raha? App installed aur updated hai, supported link hai, aur setup link fresh hai — expired link kaam nahi karta.
>
> Section media TV par nahi dikh raha? Pehle intended TVs par upload hua tha, phir publish kiya — per-TV result check karein.
>
> USB Ads nahi chal rahe? Drive mounted hai, root mein 'Ads' folder hai, format supported hai, aur Android ko All files access mila hai.
>
> TV restart ke baad app auto-start nahi ho rahi? Yeh firmware ki auto-start ya Home restrictions ki wajah se ho sakta hai — TV model ke hisaab se admin ya support se setup karwayein."

---

# CHAPTER 14 — WRAP-UP CHECKLIST (48:00–50:00)

**Shots:** Checklist graphic + quick recap cuts.

**Narration:**
> "Chaliye quick recap — video se pehle yeh checklist note kar lijiye.
>
> TV app installed hai aur network par online hai. CMS aapne TV ke current IP se khola. Password aapne admin se liya — video mein expose nahi kiya. Sahi TVs select ki — har action se pehle check kiya. Action ke baad status aur TV par result verify kiya. Screen layout publish kiya — sirf draft nahi chhoda. PC share ke liye trusted HTTPS use kiya. Aur kaam khatam hone par sharing stop ki aur shared PC se logout kiya.
>
> Aakhri baat: har TV ka IP aur login code installation ke hisaab se alag ho sakta hai. Password ke liye apne administrator se puchhein, aur koi bhi action bhejne se pehle selected TV zaroor check karein.
>
> Dhanyavaad — video dekhne ke liye!"

**End card:** Title + "Questions? Apne administrator se contact karein."

---

## D. Recording checklist (video banane se pehle)

- [ ] Android TV/Google TV par app installed, same Wi-Fi par PC + phone
- [ ] Demo ke liye safe sample files: 1 chhota video, 2-3 images, 1 PDF (non-sensitive)
- [ ] CMS login password ready — recording mein masked rahega
- [ ] Screen recorder: cursor highlight + zoom enabled
- [ ] Chapter title cards (numbered, Hindi)
- [ ] Hindi captions har shot ke liye
- [ ] Light background music — instructions ko dhake nahi
- [ ] Real IP/hostname blur ki jagah ready rakhein
- [ ] Jo feature demo na ho sake — uska "availability par nirbhar" note ready rakhein
