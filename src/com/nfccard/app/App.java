package com.nfccard.app;

import android.app.Application;

public class App extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        // Inicializace databáze
        CardDatabase.getInstance(this);
    }
}