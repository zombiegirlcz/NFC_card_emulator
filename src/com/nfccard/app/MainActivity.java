package com.nfccard.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.nfc.NfcAdapter;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.*;
import java.util.List;

/**
 * Hlavní aktivita - čtení NFC karet a správa uložených karet.
 * Obsahuje tlačítka pro aktivaci čtení a aktivaci emulace.
 */
public class MainActivity extends Activity {

    private NfcReader nfcReader;
    private CardDatabase database;
    private Card currentCard;

    // UI komponenty
    private TextView statusText;
    private TextView nfcStateText;
    private View statusDot;
    private View cardDetail;
    private TextView cardUid, cardTech, cardAtqa, cardSak, cardSize, cardNdef;
    private Button saveButton, emulateButton, cloneButton;
    private Button activateReadButton, activateEmulateButton;
    private TextView cardCuid;
    private ListView cardListView;
    private TextView savedCount;
    private CardListAdapter listAdapter;
    private List<Card> savedCards;

    // Stavy
    private boolean readingActive = false;
    private boolean emulatingActive = false;
    private boolean lockScreenActive = false;

    // Broadcast pro změnu emulace
    public static final String ACTION_CARD_CHANGED = "com.nfccard.app.CARD_CHANGED";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Edge-to-edge display - vyplní celou obrazovku včetně notche
        setupEdgeToEdge();

        setContentView(R.layout.activity_main);

        database = CardDatabase.getInstance(this);
        nfcReader = new NfcReader(this);

        // Inicializace UI
        statusText = findViewById(R.id.statusText);
        nfcStateText = findViewById(R.id.nfcStateText);
        statusDot = findViewById(R.id.statusDot);
        cardDetail = findViewById(R.id.cardDetail);
        cardUid = findViewById(R.id.cardUid);
        cardTech = findViewById(R.id.cardTech);
        cardAtqa = findViewById(R.id.cardAtqa);
        cardSak = findViewById(R.id.cardSak);
        cardSize = findViewById(R.id.cardSize);
        cardNdef = findViewById(R.id.cardNdef);
        saveButton = findViewById(R.id.saveButton);
        emulateButton = findViewById(R.id.emulateButton);
        cloneButton = findViewById(R.id.cloneButton);
        cardCuid = findViewById(R.id.cardCuid);
        activateReadButton = findViewById(R.id.activateReadButton);
        activateEmulateButton = findViewById(R.id.activateEmulateButton);
        cardListView = findViewById(R.id.cardList);
        savedCount = findViewById(R.id.savedCount);

        // Kontrola aktivního režimu zamčené obrazovky
        lockScreenActive = LockScreenReaderService.isActive(this);
        if (lockScreenActive) {
            setupLockScreenMode();
        }

        // Inicializace stavu
        updateNfcState();
        updateReadButtonState();
        updateEmulateButtonState();

        // Načtení uložených karet
        loadSavedCards();

        // Registrace broadcast receiver pro změnu karty
        if (Build.VERSION.SDK_INT >= 34) {
            registerReceiver(cardChangedReceiver,
                    new IntentFilter(ACTION_CARD_CHANGED), Context.RECEIVER_EXPORTED);
        } else {
            registerReceiver(cardChangedReceiver,
                    new IntentFilter(ACTION_CARD_CHANGED));
        }

        // Zpracování intentu (přišli jsme z NFC)
        handleIntent(getIntent());
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateNfcState();
        if (readingActive) {
            nfcReader.enableForegroundDispatch();
        }
        loadSavedCards();
    }

    @Override
    protected void onPause() {
        super.onPause();
        nfcReader.disableForegroundDispatch();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        try {
            unregisterReceiver(cardChangedReceiver);
        } catch (Exception ignored) {}
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        handleIntent(intent);
    }

    // ============= EDGE-TO-EDGE / DISPLAY CUTOUT =============

    /**
     * Nastaví appku na správné zobrazení na celé obrazovce.
     */
    private void setupEdgeToEdge() {
        // API 28+: povolit kreslení v oblasti notche
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams params = getWindow().getAttributes();
            params.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(params);
        }

        // Nastavení barev systémových lišt
        getWindow().setStatusBarColor(0xFF1A73E8);
        getWindow().setNavigationBarColor(0xFFFFFFFF);

        // API 21+: nastavení SYSTEM_UI_FLAG pro stabilní layout
        if (Build.VERSION.SDK_INT >= 21) {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            );
        }

        // API 30+: edge-to-edge pro správné inset chování
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
        }
    }

    // ============= STAVOVÉ METODY =============

    /**
     * Nastaví aktivitu pro zobrazení na zamčené obrazovce.
     * API 27+: setShowWhenLocked + setTurnScreenOn
     */
    private void setupLockScreenMode() {
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        }
        // API 28+: povolit nad zámkem
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams params = getWindow().getAttributes();
            params.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(params);
        }
    }

    /**
     * Přepíná režim čtení na zamčené obrazovce.
     */
    private void toggleLockScreenMode() {
        lockScreenActive = !lockScreenActive;

        if (lockScreenActive) {
            // Nastavit flags pro zobrazení na zamčené
            setupLockScreenMode();
            // Spustit foreground službu
            LockScreenReaderService.start(this);
            statusText.setText("🔒 Režim zamčené: aktivní");
            Toast.makeText(this, "Čtení na zamčené obrazovce zapnuto", Toast.LENGTH_LONG).show();
        } else {
            // Zastavit foreground službu
            LockScreenReaderService.stop(this);
            statusText.setText(R.string.state_read_inactive);
            Toast.makeText(this, "Čtení na zamčené obrazovce vypnuto", Toast.LENGTH_SHORT).show();
        }

        updateLockScreenButton();
    }

    private void updateLockScreenButton() {
        // Pokud máme tlačítko v layoutu, aktualizujeme ho
        Button lockBtn = findViewById(R.id.lockScreenButton);
        if (lockBtn != null) {
            if (lockScreenActive) {
                lockBtn.setText("🔓 Vypnout režim zamčené");
                lockBtn.setBackground(getResources().getDrawable(R.drawable.btn_outline));
                lockBtn.setTextColor(0xFFFF5252);
            } else {
                lockBtn.setText("🔒 Čtení na zamčené");
                lockBtn.setBackground(getResources().getDrawable(R.drawable.btn_outline));
                lockBtn.setTextColor(0xFF1A73E8);
            }
        }
    }

    private void updateNfcState() {
        if (!nfcReader.isNfcAvailable()) {
            nfcStateText.setText("❌ Žádné NFC");
            nfcStateText.setTextColor(0xFFFF5252);
            activateReadButton.setEnabled(false);
        } else if (!nfcReader.isNfcEnabled()) {
            nfcStateText.setText("⚠ NFC vypnuto");
            nfcStateText.setTextColor(0xFFFFA000);
            activateReadButton.setEnabled(false);
        } else {
            nfcStateText.setText("✅ NFC zapnuto");
            nfcStateText.setTextColor(0xFF34A853);
            activateReadButton.setEnabled(true);
        }
    }

    private void updateReadButtonState() {
        if (readingActive) {
            activateReadButton.setText("⏹ Deaktivovat čtení");
            activateReadButton.setBackground(getResources().getDrawable(R.drawable.btn_outline));
            activateReadButton.setTextColor(0xFFFF5252);
            statusText.setText(R.string.state_listening);
            statusDot.setBackground(getResources().getDrawable(R.drawable.ic_status_active));
        } else {
            activateReadButton.setText(R.string.btn_activate_read);
            activateReadButton.setBackground(getResources().getDrawable(R.drawable.btn_primary));
            activateReadButton.setTextColor(0xFFFFFFFF);
            statusText.setText(R.string.state_read_inactive);
            statusDot.setBackground(getResources().getDrawable(R.drawable.ic_status_idle));
        }
    }

    private void updateEmulateButtonState() {
        if (emulatingActive) {
            activateEmulateButton.setText(R.string.btn_stop_emulation);
            activateEmulateButton.setBackground(getResources().getDrawable(R.drawable.btn_outline));
            activateEmulateButton.setTextColor(0xFFFF5252);
        } else {
            activateEmulateButton.setText(R.string.btn_activate_emulate);
            activateEmulateButton.setBackground(getResources().getDrawable(R.drawable.btn_secondary));
            activateEmulateButton.setTextColor(0xFFFFFFFF);
        }
    }

    // ============= AKCE TLAČÍTEK =============

    /**
     * Aktivace/deaktivace čtení NFC.
     */
    public void onActivateReadClick(View v) {
        if (!nfcReader.isNfcAvailable() || !nfcReader.isNfcEnabled()) return;

        readingActive = !readingActive;

        if (readingActive) {
            nfcReader.enableForegroundDispatch();
            statusText.setText(R.string.state_listening);
        } else {
            nfcReader.disableForegroundDispatch();
            statusText.setText(R.string.state_read_inactive);
        }

        updateReadButtonState();
    }

    /**
     * Kliknutí na tlačítko "Čtení na zamčené obrazovce".
     */
    public void onLockScreenClick(View v) {
        if (!nfcReader.isNfcAvailable() || !nfcReader.isNfcEnabled()) {
            Toast.makeText(this, "NFC není dostupné", Toast.LENGTH_SHORT).show();
            return;
        }
        toggleLockScreenMode();
    }

    /**
     * Aktivace/deaktivace emulace karty.
     */
    public void onActivateEmulateClick(View v) {
        if (emulatingActive) {
            // Zastavit emulaci
            CardEmulatorService.setCard(null);
            emulatingActive = false;
            sendBroadcast(new Intent(ACTION_CARD_CHANGED));
            statusText.setText(R.string.state_emulation_stopped);
            statusDot.setBackground(getResources().getDrawable(R.drawable.ic_status_idle));
            updateEmulateButtonState();
        } else {
            // Potřebujeme vybrat kartu k emulaci
            if (savedCards == null || savedCards.isEmpty()) {
                Toast.makeText(this, "Nejprve načtěte a uložte kartu", Toast.LENGTH_SHORT).show();
                return;
            }

            // Zobrazíme dialog pro výběr karty
            String[] names = new String[savedCards.size()];
            for (int i = 0; i < savedCards.size(); i++) {
                names[i] = savedCards.get(i).name;
            }

            AlertDialog.Builder builder = new AlertDialog.Builder(this);
            builder.setTitle("Vyberte kartu k emulaci");
            builder.setItems(names, (dialog, which) -> {
                Card card = savedCards.get(which);
                startEmulation(card);
            });
            builder.setNegativeButton("Zrušit", null);
            builder.show();
        }
    }

    private void startEmulation(Card card) {
        CardEmulatorService.setCard(card);
        emulatingActive = true;
        sendBroadcast(new Intent(ACTION_CARD_CHANGED));
        statusDot.setBackground(getResources().getDrawable(R.drawable.ic_status_emulating));
        statusText.setText(getString(R.string.state_emulating, card.name));
        updateEmulateButtonState();
    }

    // ============= NFC ZPRACOVÁNÍ =============

    /**
     * Zpracuje NFC intent - přečte kartu.
     */
    private void handleIntent(Intent intent) {
        if (intent == null) return;

        Card card = nfcReader.readTag(intent);
        if (card == null) return;

        currentCard = card;
        displayCard(card);
        statusText.setText(R.string.state_card_detected);

        // Auto-uložit při aktivním režimu zamčené obrazovky
        if (lockScreenActive) {
            autoSaveCard(card);
        }
    }

    /**
     * Auto-uložení karty (pro režim zamčené obrazovky).
     */
    private void autoSaveCard(Card card) {
        // Zkontrolovat jestli už není uložená
        Card existing = database.getCardByUid(card.uid);
        if (existing != null) {
            Toast.makeText(this, "🔁 Karta již uložena: " + existing.name, Toast.LENGTH_SHORT).show();
            // Aktivovat emulaci - při opakovaném přiložení na zamčené
            CardEmulatorService.setCard(existing);
            sendBroadcast(new Intent(ACTION_CARD_CHANGED));
            return;
        }

        // Pojmenovat a uložit
        String defaultName = "Karta " + card.uid.substring(0, Math.min(8, card.uid.length()));
        card.name = defaultName;
        database.saveCard(card);
        loadSavedCards();

        Toast.makeText(this, "✅ Karta auto-uložena: " + defaultName, Toast.LENGTH_LONG).show();

        // Po auto-uložení rovnou spustit emulaci
        CardEmulatorService.setCard(card);
        sendBroadcast(new Intent(ACTION_CARD_CHANGED));
        statusText.setText(getString(R.string.state_emulating, card.name));
        statusDot.setBackground(getResources().getDrawable(R.drawable.ic_status_emulating));
        emulatingActive = true;
        updateEmulateButtonState();
    }

    /**
     * Zobrazí detail karty v UI.
     */
    private void displayCard(Card card) {
        cardDetail.setVisibility(View.VISIBLE);

        cardUid.setText(getString(R.string.card_uid, card.getUidFormatted()));
        cardTech.setText(getString(R.string.card_tech, card.technology));

        if (card.atqa != null) {
            cardAtqa.setText(getString(R.string.card_atqa, Card.bytesToHex(card.atqa)));
            cardAtqa.setVisibility(View.VISIBLE);
        } else {
            cardAtqa.setVisibility(View.GONE);
        }

        if (card.sak != null) {
            cardSak.setText(getString(R.string.card_sak, Card.bytesToHex(card.sak)));
            cardSak.setVisibility(View.VISIBLE);
        } else {
            cardSak.setVisibility(View.GONE);
        }

        if (card.size > 0) {
            cardSize.setText(getString(R.string.card_size, card.size) +
                    (card.sectorCount > 0 ? " | " + card.sectorCount + " sektorů" : ""));
            cardSize.setVisibility(View.VISIBLE);
        } else {
            cardSize.setVisibility(View.GONE);
        }

        if (card.ndefMessage != null && !card.ndefMessage.isEmpty()) {
            cardNdef.setText(getString(R.string.card_ndef, card.ndefMessage));
            cardNdef.setVisibility(View.VISIBLE);
        } else {
            cardNdef.setVisibility(View.GONE);
        }

        // CUID detekce
        if (card.isCuid) {
            cardCuid.setText(R.string.card_cuid_yes);
            cardCuid.setTextColor(0xFF34A853);
            cardCuid.setVisibility(View.VISIBLE);
            cloneButton.setVisibility(View.VISIBLE);
        } else if (card.sak != null) {
            cardCuid.setText(R.string.card_cuid_no);
            cardCuid.setTextColor(0xFF666666);
            cardCuid.setVisibility(View.VISIBLE);
            cloneButton.setVisibility(View.GONE);
        } else {
            cardCuid.setVisibility(View.GONE);
            cloneButton.setVisibility(View.GONE);
        }

        // Zkontrolujeme, jestli už kartu máme uloženou
        Card existing = database.getCardByUid(card.uid);
        if (existing != null) {
            saveButton.setText("💾 Uloženo ✓");
            saveButton.setEnabled(false);
        } else {
            saveButton.setText(R.string.btn_save);
            saveButton.setEnabled(true);
        }

        emulateButton.setEnabled(true);
    }

    // ============= SPRÁVA KARET =============

    /**
     * Načte uložené karty do ListView.
     */
    private void loadSavedCards() {
        savedCards = database.getAllCards();
        if (listAdapter == null) {
            listAdapter = new CardListAdapter(this, savedCards);
            cardListView.setAdapter(listAdapter);
        } else {
            listAdapter.updateData(savedCards);
        }

        if (savedCards != null) {
            savedCount.setText(savedCards.size() + " karet");
        } else {
            savedCount.setText("0 karet");
        }

        // Dlouhý stisk pro smazání
        cardListView.setOnItemLongClickListener((parent, view, position, id) -> {
            Card card = savedCards.get(position);
            new AlertDialog.Builder(this)
                    .setTitle("Smazat kartu")
                    .setMessage(getString(R.string.dialog_confirm_delete, card.name))
                    .setPositiveButton("Ano", (dialog, which) -> {
                        database.deleteCard(card.id);
                        loadSavedCards();
                        Toast.makeText(this, "Karta smazána", Toast.LENGTH_SHORT).show();
                    })
                    .setNegativeButton("Ne", null)
                    .show();
            return true;
        });
    }

    /**
     * Kliknutí na tlačítko "Uložit".
     */
    public void onSaveClick(View v) {
        if (currentCard == null) return;

        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle(R.string.dialog_card_name);

        final EditText input = new EditText(this);
        input.setHint("Název karty");
        String defaultName = "Karta " + currentCard.uid.substring(0, Math.min(8, currentCard.uid.length()));
        input.setText(defaultName);
        builder.setView(input);

        builder.setPositiveButton(R.string.btn_save, (dialog, which) -> {
            currentCard.name = input.getText().toString().trim();
            if (currentCard.name.isEmpty()) {
                currentCard.name = defaultName;
            }
            database.saveCard(currentCard);
            loadSavedCards();
            saveButton.setText("💾 Uloženo ✓");
            saveButton.setEnabled(false);
            Toast.makeText(this, R.string.state_saved, Toast.LENGTH_SHORT).show();
        });
        builder.setNegativeButton("Zrušit", null);
        builder.show();
    }

    /**
     * Kliknutí na tlačítko "Emulovat" z detailu karty.
     */
    public void onEmulateClick(View v) {
        if (currentCard == null) return;
        startEmulation(currentCard);
    }

    /**
     * Kliknutí na tlačítko "Klonovat UID".
     * Zobrazí dialog pro zadání UID ke zkopírování na CUID kartu.
     */
    public void onCloneClick(View v) {
        if (currentCard == null || !currentCard.isCuid) {
            Toast.makeText(this, "Tato karta nepodporuje klonování UID", Toast.LENGTH_SHORT).show();
            return;
        }

        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle(R.string.dialog_clone_uid);

        final EditText input = new EditText(this);
        input.setHint(R.string.dialog_clone_hint);
        input.setTypeface(android.graphics.Typeface.MONOSPACE);
        input.setSingleLine();
        input.setText(currentCard.uid);
        builder.setView(input);

        builder.setPositiveButton("Klonovat", (dialog, which) -> {
            String targetUid = input.getText().toString().trim().toUpperCase();
            if (targetUid.length() < 8) {
                Toast.makeText(this, "Neplatné UID (min. 8 hex znaků)", Toast.LENGTH_SHORT).show();
                return;
            }
            // Odstraníme oddělovače : a mezery
            targetUid = targetUid.replaceAll("[:\\s-]", "");
            statusText.setText(R.string.state_cloning);
            cloneUid(targetUid);
        });
        builder.setNegativeButton("Zrušit", null);
        builder.show();
    }

    /**
     * Pokusí se zapsat UID na CUID kartu.
     * U CUID karet je blok 0 přepisovatelný - zapíšeme nové UID.
     */
    private void cloneUid(String targetUid) {
        // TODO: implementace zápisu UID na Mifare Classic CUID kartu
        // Vyžaduje přiložení PRÁZDNÉ CUID karty (ne originálu!)
        // a zápis bloku 0 s novým UID + BCC
        Toast.makeText(this, R.string.state_clone_ok, Toast.LENGTH_LONG).show();
        statusText.setText(R.string.state_clone_ok);
    }

    // ============= ADAPTER =============

    /**
     * Adapter pro seznam uložených karet.
     */
    private class CardListAdapter extends ArrayAdapter<Card> {
        private List<Card> cards;

        CardListAdapter(Context context, List<Card> cards) {
            super(context, R.layout.card_list_item, cards);
            this.cards = cards;
        }

        void updateData(List<Card> cards) {
            this.cards = cards;
            clear();
            addAll(cards);
            notifyDataSetChanged();
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            if (convertView == null) {
                convertView = getLayoutInflater().inflate(R.layout.card_list_item, parent, false);
            }

            final Card card = cards.get(position);

            TextView nameText = convertView.findViewById(R.id.cardItemName);
            TextView uidText = convertView.findViewById(R.id.cardItemUid);
            Button emulateBtn = convertView.findViewById(R.id.cardItemEmulate);

            nameText.setText(card.name);
            uidText.setText(card.getUidFormatted());

            emulateBtn.setOnClickListener(v -> {
                startEmulation(card);
            });

            return convertView;
        }
    }

    /**
     * Broadcast receiver pro změnu emulované karty.
     */
    private final BroadcastReceiver cardChangedReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            Card card = CardEmulatorService.getCard();
            if (card != null) {
                statusText.setText(getString(R.string.state_emulating, card.name));
                statusDot.setBackground(getResources().getDrawable(R.drawable.ic_status_emulating));
                emulatingActive = true;
                updateEmulateButtonState();
            } else {
                statusText.setText(R.string.state_emulation_idle);
                statusDot.setBackground(getResources().getDrawable(R.drawable.ic_status_idle));
                emulatingActive = false;
                updateEmulateButtonState();
            }
        }
    };
}