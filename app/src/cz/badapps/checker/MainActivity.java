package cz.badapps.checker;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class MainActivity extends Activity {
    private static final int MAX_BYTES = 5 * 1024 * 1024;
    private static final String CACHE = "bad-apps.json";

    private EditText urlField;
    private TextView status;
    private LinearLayout results;
    private Button updateButton;
    private Button scanButton;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        root.setPadding(pad, pad, pad, pad);

        urlField = new EditText(this);
        urlField.setHint("https://raw.githubusercontent.com/UZIVATEL/REPO/main/data/bad-apps.json");
        urlField.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        urlField.setText(prefs().getString("url", ""));
        root.addView(urlField);

        updateButton = new Button(this);
        updateButton.setText("Aktualizovat seznam");
        updateButton.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { update(); }
        });
        root.addView(updateButton);

        scanButton = new Button(this);
        scanButton.setText("Zkontrolovat telefon");
        scanButton.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { scan(); }
        });
        root.addView(scanButton);

        status = new TextView(this);
        status.setPadding(0, pad, 0, pad);
        root.addView(status);

        results = new LinearLayout(this);
        results.setOrientation(LinearLayout.VERTICAL);
        root.addView(results);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(root);
        setContentView(scroll);
        scan();
    }

    private SharedPreferences prefs() {
        return getSharedPreferences("settings", MODE_PRIVATE);
    }

    private void busy(boolean on) {
        updateButton.setEnabled(!on);
        scanButton.setEnabled(!on);
    }

    private void update() {
        final String url = urlField.getText().toString().trim();
        if (!url.startsWith("https://")) {
            status.setText("Zadej adresu seznamu začínající https://");
            return;
        }
        prefs().edit().putString("url", url).apply();
        busy(true);
        status.setText("Stahuji…");
        new Thread(new Runnable() {
            public void run() {
                String error = null;
                try {
                    download(url);
                } catch (Exception e) {
                    error = e.getMessage();
                }
                final String result = error;
                runOnUiThread(new Runnable() {
                    public void run() {
                        busy(false);
                        if (result == null) scan();
                        else status.setText("Aktualizace se nepovedla: " + result);
                    }
                });
            }
        }).start();
    }

    private void download(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(15000);
        try {
            if (c.getResponseCode() != 200) throw new IOException("HTTP " + c.getResponseCode());
            byte[] data = readAll(c.getInputStream());
            // Ověřit formát dřív, než přepíšeme funkční seznam.
            JSONObject json = new JSONObject(new String(data, "UTF-8"));
            if (json.getJSONArray("apps").length() == 0) throw new IOException("prázdný seznam");
            json.getJSONArray("certificates");
            File tmp = new File(getFilesDir(), CACHE + ".tmp");
            FileOutputStream out = new FileOutputStream(tmp);
            try {
                out.write(data);
            } finally {
                out.close();
            }
            if (!tmp.renameTo(new File(getFilesDir(), CACHE))) throw new IOException("nelze uložit");
        } finally {
            c.disconnect();
        }
    }

    private static byte[] readAll(InputStream in) throws IOException {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
                if (out.size() > MAX_BYTES) throw new IOException("soubor je příliš velký");
            }
            return out.toByteArray();
        } finally {
            in.close();
        }
    }

    private JSONObject loadList() throws Exception {
        File cached = new File(getFilesDir(), CACHE);
        InputStream in = cached.exists() ? new FileInputStream(cached) : getAssets().open(CACHE);
        return new JSONObject(new String(readAll(in), "UTF-8"));
    }

    private void scan() {
        busy(true);
        results.removeAllViews();
        status.setText("Kontroluji…");
        new Thread(new Runnable() {
            public void run() {
                final List<String[]> found = new ArrayList<String[]>();
                String message;
                try {
                    message = findMatches(found);
                } catch (Exception e) {
                    message = "Kontrola se nepovedla: " + e.getMessage();
                }
                final String text = message;
                runOnUiThread(new Runnable() {
                    public void run() {
                        busy(false);
                        status.setText(text);
                        for (String[] f : found) addResult(f[0], f[1]);
                    }
                });
            }
        }).start();
    }

    /** Naplní found dvojicemi {balíček, popis} a vrátí souhrn. */
    @SuppressWarnings("deprecation")
    private String findMatches(List<String[]> found) throws Exception {
        JSONObject list = loadList();
        Map<String, JSONObject> bad = new HashMap<String, JSONObject>();
        JSONArray apps = list.getJSONArray("apps");
        for (int i = 0; i < apps.length(); i++) {
            JSONObject a = apps.getJSONObject(i);
            bad.put(a.getString("package"), a);
        }
        Map<String, String> badCerts = new HashMap<String, String>();
        JSONArray certs = list.getJSONArray("certificates");
        for (int i = 0; i < certs.length(); i++) {
            JSONObject c = certs.getJSONObject(i);
            badCerts.put(c.getString("sha1"), c.getString("name"));
        }

        PackageManager pm = getPackageManager();
        List<PackageInfo> installed = pm.getInstalledPackages(0);
        MessageDigest sha1 = MessageDigest.getInstance("SHA-1");
        for (PackageInfo p : installed) {
            ApplicationInfo info = p.applicationInfo;
            String label = info == null ? p.packageName : info.loadLabel(pm).toString();
            JSONObject hit = bad.get(p.packageName);
            if (hit != null) {
                found.add(new String[]{p.packageName, label + "\n" + p.packageName
                        + "\n" + category(hit.getString("category")) + ": " + hit.getString("name")
                        + "\nZdroj: " + hit.getString("source")});
                continue;
            }
            if (info == null || (info.flags & ApplicationInfo.FLAG_SYSTEM) != 0) continue;
            try {
                Signature[] signatures = pm.getPackageInfo(p.packageName,
                        PackageManager.GET_SIGNATURES).signatures;
                if (signatures == null) continue;
                for (Signature s : signatures) {
                    StringBuilder hex = new StringBuilder();
                    for (byte b : sha1.digest(s.toByteArray())) hex.append(String.format("%02X", b & 0xff));
                    String name = badCerts.get(hex.toString());
                    if (name != null) {
                        found.add(new String[]{p.packageName, label + "\n" + p.packageName
                                + "\nMOŽNÁ shoda: stejný podpisový certifikát jako " + name});
                        break;
                    }
                }
            } catch (PackageManager.NameNotFoundException ignored) {
                // aplikace mezitím odinstalována
            }
        }
        return "Zkontrolováno aplikací: " + installed.size()
                + "\nSeznam z " + list.optString("updated", "?") + " (" + bad.size() + " balíčků)\n"
                + (found.isEmpty()
                    ? "Žádná shoda se seznamem. To ale nezaručuje, že je telefon čistý."
                    : "Nalezeno: " + found.size() + ". Klepnutím otevřeš detail aplikace.\n"
                      + "Pokud tě někdo může sledovat, neodinstalovávej hned – pozná to. "
                      + "Poraď se z jiného zařízení, např. stopstalkerware.org.");
    }

    private static String category(String c) {
        if (c.equals("stalkerware")) return "Špionážní aplikace";
        if (c.equals("watchware")) return "Sledovací / rodičovská aplikace (může být legitimní)";
        if (c.equals("spyware")) return "Spyware";
        if (c.equals("infected")) return "Obsahovala škodlivý modul (aktualizovaná verze může být v pořádku)";
        return "Škodlivá aplikace";
    }

    private void addResult(final String packageName, String text) {
        TextView row = new TextView(this);
        row.setText(text);
        row.setTextSize(16);
        row.setPadding(0, 24, 0, 24);
        row.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + packageName)));
            }
        });
        results.addView(row);
    }
}
