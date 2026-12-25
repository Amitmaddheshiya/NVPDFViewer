package com.nextview.pdfviewer;

import androidx.annotation.NonNull;
import com.facebook.react.ReactPackage;
import com.facebook.react.bridge.NativeModule;
import com.facebook.react.bridge.ReactApplicationContext;
import com.facebook.react.uimanager.ViewManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class HardwareKeyPackage implements ReactPackage {
    @NonNull
    @Override
    public List<NativeModule> createNativeModules(@NonNull ReactApplicationContext reactContext) {
        List<NativeModule> modules = new ArrayList<>();
        modules.add(new HardwareKeyModule(reactContext));
        modules.add(new VisitorDiagnosticsModule(reactContext));
        return modules;
    }

    @NonNull
    @Override
    public List<ViewManager> createViewManagers(@NonNull ReactApplicationContext reactContext) {
        List<ViewManager> managers = new ArrayList<>();
        managers.add(new VisitorCameraPreviewViewManager());
        managers.add(new VisitorAvatarViewManager());
        managers.add(new VisitorCelebrationViewManager());
        managers.add(new PublishedHdmiViewManager());
        return managers;
    }
}
