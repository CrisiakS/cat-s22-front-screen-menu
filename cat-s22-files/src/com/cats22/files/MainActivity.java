package com.cats22.files;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {
    private final File rootDir = Environment.getExternalStorageDirectory();
    private File currentDir = rootDir;
    private final List<File> entries = new ArrayList<File>();
    private boolean sortByDate = false;
    private boolean showHidden = false;

    // Copy / Move clipboard
    private File clipFile = null;
    private boolean clipIsCut = false;

    private TextView pathView;
    private TextView infoView;
    private LinearLayout pasteBar;
    private TextView pasteLabel;
    private ListView listView;
    private FileAdapter adapter;
    private Button sortBtn;
    private MediaPlayer activePlayer;

    private final SimpleDateFormat dateFmt = new SimpleDateFormat("dd.MM HH:mm", Locale.getDefault());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF0E1014);

        // --- TOP HEADER BAR ---
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setBackgroundColor(0xFF161920);
        topBar.setPadding(dp(6), dp(5), dp(6), dp(5));

        Button upBtn = makeBtn("↑", 0xFF252A34, Color.WHITE);
        upBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { navigateUp(); }
        });

        pathView = new TextView(this);
        pathView.setTextColor(Color.WHITE);
        pathView.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        pathView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        pathView.setSingleLine(true);
        pathView.setPadding(dp(6), 0, dp(6), 0);

        Button newDirBtn = makeBtn("+DIR", 0xFF252A34, 0xFF4ADE80);
        newDirBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { promptNewFolder(); }
        });

        sortBtn = makeBtn("A-Z", 0xFF252A34, 0xFFD1D5DB);
        sortBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                sortByDate = !sortByDate;
                sortBtn.setText(sortByDate ? "DATA" : "A-Z");
                reload();
            }
        });

        topBar.addView(upBtn, new LinearLayout.LayoutParams(dp(34), dp(30)));
        topBar.addView(pathView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(dp(44), dp(30));
        bLp.leftMargin = dp(4);
        topBar.addView(newDirBtn, bLp);
        topBar.addView(sortBtn, bLp);
        root.addView(topBar);

        // --- QUICK SHORTCUTS ROW ---
        LinearLayout quickBar = new LinearLayout(this);
        quickBar.setOrientation(LinearLayout.HORIZONTAL);
        quickBar.setBackgroundColor(0xFF12151B);
        quickBar.setPadding(dp(4), dp(3), dp(4), dp(4));

        addShortcut(quickBar, "Główny", rootDir);
        addShortcut(quickBar, "Zdjęcia", new File(rootDir, "DCIM"));
        addShortcut(quickBar, "Pobrane", new File(rootDir, "Download"));
        addShortcut(quickBar, "Nagrania", new File(rootDir, "Music/CoverNotes"));
        root.addView(quickBar);

        // --- PASTE BAR (visible only when Copy/Cut active) ---
        pasteBar = new LinearLayout(this);
        pasteBar.setOrientation(LinearLayout.HORIZONTAL);
        pasteBar.setGravity(Gravity.CENTER_VERTICAL);
        pasteBar.setBackgroundColor(0xFF1D3524);
        pasteBar.setPadding(dp(6), dp(4), dp(6), dp(4));
        pasteBar.setVisibility(View.GONE);

        pasteLabel = new TextView(this);
        pasteLabel.setTextColor(Color.WHITE);
        pasteLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        pasteLabel.setSingleLine(true);

        Button pasteBtn = makeBtn("WKLEJ", 0xFF22C55E, Color.BLACK);
        pasteBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { doPaste(); }
        });
        Button cancelClipBtn = makeBtn("✕", 0xFF374151, Color.WHITE);
        cancelClipBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { clearClipboard(); }
        });

        pasteBar.addView(pasteLabel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(dp(56), dp(28));
        pLp.leftMargin = dp(4);
        pasteBar.addView(pasteBtn, pLp);
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(dp(30), dp(28));
        cLp.leftMargin = dp(4);
        pasteBar.addView(cancelClipBtn, cLp);
        root.addView(pasteBar);

        // --- FILE LIST ---
        listView = new ListView(this);
        listView.setBackgroundColor(0xFF0E1014);
        listView.setDividerHeight(1);
        adapter = new FileAdapter();
        listView.setAdapter(adapter);
        listView.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int pos, long id) {
                if (pos < 0 || pos >= entries.size()) return;
                File f = entries.get(pos);
                if (f.isDirectory()) {
                    openDir(f);
                } else {
                    openFileSmart(f);
                }
            }
        });
        listView.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            @Override
            public boolean onItemLongClick(AdapterView<?> parent, View view, int pos, long id) {
                if (pos < 0 || pos >= entries.size()) return false;
                showFileActions(entries.get(pos));
                return true;
            }
        });
        root.addView(listView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // --- BOTTOM STATUS LINE ---
        infoView = new TextView(this);
        infoView.setBackgroundColor(0xFF161920);
        infoView.setTextColor(0xFF9CA3AF);
        infoView.setTypeface(Typeface.MONOSPACE);
        infoView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        infoView.setPadding(dp(8), dp(4), dp(8), dp(4));
        infoView.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                showHidden = !showHidden;
                reload();
                toast(showHidden ? "Pokazuję ukryte pliki" : "Ukryto pliki z kropką");
            }
        });
        root.addView(infoView);

        setContentView(root);
        checkStorageAndLoad();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (Environment.isExternalStorageManager() || checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED) {
            reload();
        }
    }

    @Override
    protected void onDestroy() {
        stopPlayer();
        super.onDestroy();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            if (!currentDir.equals(rootDir) && currentDir.getParentFile() != null) {
                navigateUp();
                return true;
            }
        } else if (keyCode == KeyEvent.KEYCODE_MENU || keyCode == KeyEvent.KEYCODE_STAR) {
            int sel = listView.getSelectedItemPosition();
            if (sel >= 0 && sel < entries.size()) {
                showFileActions(entries.get(sel));
                return true;
            }
        }
        return super.onKeyDown(keyCode, event);
    }

    private void checkStorageAndLoad() {
        if (!Environment.isExternalStorageManager()) {
            try {
                Intent i = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:" + getPackageName()));
                startActivity(i);
            } catch (Exception e) {
                requestPermissions(new String[]{
                        Manifest.permission.READ_EXTERNAL_STORAGE,
                        Manifest.permission.WRITE_EXTERNAL_STORAGE
                }, 1);
            }
        }
        reload();
    }

    private void addShortcut(LinearLayout bar, String label, final File target) {
        Button b = makeBtn(label, 0xFF1D222C, 0xFFE5E7EB);
        b.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (!target.exists()) target.mkdirs();
                openDir(target);
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(26), 1f);
        lp.leftMargin = dp(2);
        lp.rightMargin = dp(2);
        bar.addView(b, lp);
    }

    private void openDir(File dir) {
        if (dir == null || !dir.exists() || !dir.isDirectory()) {
            toast("Folder niedostępny");
            return;
        }
        currentDir = dir;
        reload();
        listView.setSelection(0);
    }

    private void navigateUp() {
        File parent = currentDir.getParentFile();
        if (parent != null && parent.canRead()) {
            openDir(parent);
        } else {
            openDir(rootDir);
        }
    }

    private void reload() {
        entries.clear();
        File[] list = currentDir.listFiles();
        if (list != null) {
            for (File f : list) {
                if (!showHidden && f.getName().startsWith(".")) continue;
                entries.add(f);
            }
        }
        Collections.sort(entries, new Comparator<File>() {
            @Override
            public int compare(File a, File b) {
                if (a.isDirectory() != b.isDirectory()) return a.isDirectory() ? -1 : 1;
                if (sortByDate) return Long.compare(b.lastModified(), a.lastModified());
                return a.getName().compareToIgnoreCase(b.getName());
            }
        });
        adapter.notifyDataSetChanged();

        String rel = currentDir.getAbsolutePath().replace(rootDir.getAbsolutePath(), "");
        pathView.setText(rel.isEmpty() ? "/sdcard" : rel);
        long freeMb = rootDir.getUsableSpace() / (1024L * 1024L);
        infoView.setText(entries.size() + " elem. · Wolne: " + freeMb + " MB · Przytrzymaj=Opcje");
    }

    private void openFileSmart(File f) {
        String name = f.getName().toLowerCase(Locale.ROOT);
        if (name.endsWith(".jpg") || name.endsWith(".jpeg") || name.endsWith(".png") || name.endsWith(".webp")) {
            showImageViewer(f);
        } else if (name.endsWith(".m4a") || name.endsWith(".mp3") || name.endsWith(".wav") || name.endsWith(".ogg")) {
            showAudioPlayer(f);
        } else if (name.endsWith(".txt") || name.endsWith(".log") || name.endsWith(".json")
                || name.endsWith(".xml") || name.endsWith(".csv") || name.endsWith(".md") || name.endsWith(".sh")) {
            showTextViewer(f);
        } else {
            openWithSystem(f);
        }
    }

    private void openWithSystem(File f) {
        try {
            Uri uri = LocalFileProvider.uriForFile(f);
            String mime = getContentResolver().getType(uri);
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(uri, mime != null ? mime : "*/*");
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(i, "Otwórz w..."));
        } catch (Exception e) {
            toast("Brak aplikacji do otwarcia tego pliku");
        }
    }

    private void shareFile(File f) {
        try {
            Uri uri = LocalFileProvider.uriForFile(f);
            String mime = getContentResolver().getType(uri);
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType(mime != null ? mime : "*/*");
            i.putExtra(Intent.EXTRA_STREAM, uri);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(i, "Udostępnij"));
        } catch (Exception e) {
            toast("Błąd udostępniania");
        }
    }

    private void showImageViewer(final File f) {
        try {
            BitmapFactory.Options bo = new BitmapFactory.Options();
            bo.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(f.getAbsolutePath(), bo);
            int sample = 1;
            while (bo.outWidth / sample > 800 || bo.outHeight / sample > 800) sample *= 2;
            bo.inJustDecodeBounds = false;
            bo.inSampleSize = sample;
            Bitmap bmp = BitmapFactory.decodeFile(f.getAbsolutePath(), bo);
            if (bmp == null) { openWithSystem(f); return; }

            ImageView iv = new ImageView(this);
            iv.setImageBitmap(bmp);
            iv.setAdjustViewBounds(true);
            iv.setBackgroundColor(Color.BLACK);
            iv.setPadding(dp(4), dp(4), dp(4), dp(4));

            new AlertDialog.Builder(this)
                    .setTitle(f.getName() + " (" + formatSize(f.length()) + ")")
                    .setView(iv)
                    .setPositiveButton("Zamknij", null)
                    .setNeutralButton("Udostępnij", new DialogInterface.OnClickListener() {
                        @Override public void onClick(DialogInterface d, int w) { shareFile(f); }
                    })
                    .setNegativeButton("Usuń", new DialogInterface.OnClickListener() {
                        @Override public void onClick(DialogInterface d, int w) { confirmDelete(f); }
                    })
                    .show();
        } catch (Exception e) {
            openWithSystem(f);
        }
    }

    private void showAudioPlayer(final File f) {
        stopPlayer();
        try {
            activePlayer = new MediaPlayer();
            activePlayer.setDataSource(f.getAbsolutePath());
            activePlayer.prepare();
            activePlayer.start();
            int sec = activePlayer.getDuration() / 1000;
            String dur = String.format(Locale.US, "%02d:%02d", sec / 60, sec % 60);

            new AlertDialog.Builder(this)
                    .setTitle(f.getName())
                    .setMessage("Odtwarzam nagranie (" + dur + ", " + formatSize(f.length()) + ")")
                    .setPositiveButton("Stop", new DialogInterface.OnClickListener() {
                        @Override public void onClick(DialogInterface d, int w) { stopPlayer(); }
                    })
                    .setNeutralButton("Udostępnij", new DialogInterface.OnClickListener() {
                        @Override public void onClick(DialogInterface d, int w) { stopPlayer(); shareFile(f); }
                    })
                    .setOnDismissListener(new DialogInterface.OnDismissListener() {
                        @Override public void onDismiss(DialogInterface d) { stopPlayer(); }
                    })
                    .show();
        } catch (Exception e) {
            stopPlayer();
            openWithSystem(f);
        }
    }

    private void stopPlayer() {
        if (activePlayer != null) {
            try { activePlayer.stop(); } catch (Exception ignored) {}
            try { activePlayer.release(); } catch (Exception ignored) {}
            activePlayer = null;
        }
    }

    private void showTextViewer(File f) {
        StringBuilder sb = new StringBuilder();
        BufferedReader br = null;
        try {
            br = new BufferedReader(new InputStreamReader(new FileInputStream(f), "UTF-8"));
            String line;
            int chars = 0;
            while ((line = br.readLine()) != null && chars < 16000) {
                sb.append(line).append('\n');
                chars += line.length();
            }
        } catch (Exception e) {
            toast("Błąd odczytu");
            return;
        } finally {
            if (br != null) try { br.close(); } catch (Exception ignored) {}
        }

        ScrollView sv = new ScrollView(this);
        TextView tv = new TextView(this);
        tv.setText(sb.toString());
        tv.setTypeface(Typeface.MONOSPACE);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        tv.setPadding(dp(10), dp(8), dp(10), dp(8));
        sv.addView(tv);

        new AlertDialog.Builder(this)
                .setTitle(f.getName())
                .setView(sv)
                .setPositiveButton("Zamknij", null)
                .show();
    }

    private void showFileActions(final File f) {
        String[] actions = f.isDirectory()
                ? new String[]{"Zmień nazwę", "Kopiuj", "Przenieś (Wytnij)", "Usuń", "Szczegóły"}
                : new String[]{"Otwórz w systemie", "Udostępnij", "Zmień nazwę", "Kopiuj", "Przenieś (Wytnij)", "Usuń", "Szczegóły"};
        final boolean isDir = f.isDirectory();

        new AlertDialog.Builder(this)
                .setTitle(f.getName())
                .setItems(actions, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        if (isDir) {
                            if (which == 0) promptRename(f);
                            else if (which == 1) setClipboard(f, false);
                            else if (which == 2) setClipboard(f, true);
                            else if (which == 3) confirmDelete(f);
                            else if (which == 4) showDetails(f);
                        } else {
                            if (which == 0) openWithSystem(f);
                            else if (which == 1) shareFile(f);
                            else if (which == 2) promptRename(f);
                            else if (which == 3) setClipboard(f, false);
                            else if (which == 4) setClipboard(f, true);
                            else if (which == 5) confirmDelete(f);
                            else if (which == 6) showDetails(f);
                        }
                    }
                })
                .show();
    }

    private void promptNewFolder() {
        final EditText et = new EditText(this);
        et.setHint("Nazwa folderu");
        new AlertDialog.Builder(this)
                .setTitle("Nowy folder")
                .setView(et)
                .setPositiveButton("Utwórz", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        String n = et.getText().toString().trim();
                        if (!n.isEmpty()) {
                            File nf = new File(currentDir, n);
                            if (nf.mkdirs()) { reload(); toast("Utworzono"); }
                            else toast("Nie udało się utworzyć");
                        }
                    }
                })
                .setNegativeButton("Anuluj", null)
                .show();
    }

    private void promptRename(final File f) {
        final EditText et = new EditText(this);
        et.setText(f.getName());
        new AlertDialog.Builder(this)
                .setTitle("Zmień nazwę")
                .setView(et)
                .setPositiveButton("Zapisz", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        String n = et.getText().toString().trim();
                        if (!n.isEmpty() && !n.equals(f.getName())) {
                            File dst = new File(f.getParentFile(), n);
                            if (f.renameTo(dst)) { reload(); toast("Zmieniono nazwę"); }
                            else toast("Błąd zmiany nazwy");
                        }
                    }
                })
                .setNegativeButton("Anuluj", null)
                .show();
    }

    private void confirmDelete(final File f) {
        new AlertDialog.Builder(this)
                .setTitle("Usunąć?")
                .setMessage(f.getName() + (f.isDirectory() ? "\n(cały folder wraz z zawartością)" : ""))
                .setPositiveButton("Usuń", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        if (deleteRecursive(f)) { reload(); toast("Usunięto"); }
                        else toast("Błąd usuwania");
                    }
                })
                .setNegativeButton("Anuluj", null)
                .show();
    }

    private void showDetails(File f) {
        String msg = "Ścieżka:\n" + f.getAbsolutePath()
                + "\n\nRozmiar: " + (f.isDirectory() ? "Folder" : (formatSize(f.length()) + " (" + f.length() + " B)"))
                + "\nZmodyfikowano: " + dateFmt.format(new Date(f.lastModified()));
        new AlertDialog.Builder(this).setTitle(f.getName()).setMessage(msg).setPositiveButton("OK", null).show();
    }

    private void setClipboard(File f, boolean cut) {
        clipFile = f;
        clipIsCut = cut;
        pasteLabel.setText((cut ? "Przenieś: " : "Kopiuj: ") + f.getName());
        pasteBar.setVisibility(View.VISIBLE);
    }

    private void clearClipboard() {
        clipFile = null;
        pasteBar.setVisibility(View.GONE);
    }

    private void doPaste() {
        if (clipFile == null || !clipFile.exists()) { clearClipboard(); return; }
        File dst = new File(currentDir, clipFile.getName());
        if (dst.equals(clipFile)) { toast("Ten sam folder"); return; }
        boolean ok;
        if (clipIsCut) {
            ok = clipFile.renameTo(dst);
            if (!ok) {
                ok = copyRecursive(clipFile, dst) && deleteRecursive(clipFile);
            }
        } else {
            ok = copyRecursive(clipFile, dst);
        }
        toast(ok ? (clipIsCut ? "Przeniesiono" : "Skopiowano") : "Błąd operacji");
        clearClipboard();
        reload();
    }

    private boolean copyRecursive(File src, File dst) {
        try {
            if (src.isDirectory()) {
                if (!dst.exists() && !dst.mkdirs()) return false;
                File[] children = src.listFiles();
                if (children != null) {
                    for (File c : children) {
                        if (!copyRecursive(c, new File(dst, c.getName()))) return false;
                    }
                }
                return true;
            } else {
                FileInputStream in = new FileInputStream(src);
                FileOutputStream out = new FileOutputStream(dst);
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
                in.close();
                out.close();
                return true;
            }
        } catch (Exception e) {
            return false;
        }
    }

    private boolean deleteRecursive(File f) {
        if (f.isDirectory()) {
            File[] children = f.listFiles();
            if (children != null) {
                for (File c : children) deleteRecursive(c);
            }
        }
        return f.delete();
    }

    private class FileAdapter extends BaseAdapter {
        @Override public int getCount() { return entries.size(); }
        @Override public Object getItem(int pos) { return entries.get(pos); }
        @Override public long getItemId(int pos) { return pos; }

        @Override
        public View getView(int pos, View convertView, ViewGroup parent) {
            LinearLayout row;
            TextView tag, name, meta;
            if (convertView == null) {
                row = new LinearLayout(MainActivity.this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(8), dp(7), dp(8), dp(7));

                tag = new TextView(MainActivity.this);
                tag.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
                tag.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
                tag.setGravity(Gravity.CENTER);

                LinearLayout col = new LinearLayout(MainActivity.this);
                col.setOrientation(LinearLayout.VERTICAL);
                col.setPadding(dp(8), 0, 0, 0);

                name = new TextView(MainActivity.this);
                name.setTextColor(Color.WHITE);
                name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
                name.setSingleLine(true);

                meta = new TextView(MainActivity.this);
                meta.setTextColor(0xFF9CA3AF);
                meta.setTypeface(Typeface.MONOSPACE);
                meta.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);

                col.addView(name);
                col.addView(meta);
                row.addView(tag, new LinearLayout.LayoutParams(dp(38), dp(24)));
                row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                row.setTag(new TextView[]{tag, name, meta});
            } else {
                row = (LinearLayout) convertView;
                TextView[] holder = (TextView[]) row.getTag();
                tag = holder[0]; name = holder[1]; meta = holder[2];
            }

            File f = entries.get(pos);
            name.setText(f.getName());
            String dt = dateFmt.format(new Date(f.lastModified()));
            if (f.isDirectory()) {
                styleTag(tag, "DIR", 0xFF3A3114, 0xFFFFCD11);
                File[] ch = f.listFiles();
                meta.setText((ch != null ? ch.length : 0) + " elem. · " + dt);
            } else {
                String ext = extOf(f.getName());
                if (ext.equals("JPG") || ext.equals("PNG") || ext.equals("JPEG")) {
                    styleTag(tag, "IMG", 0xFF143023, 0xFF4ADE80);
                } else if (ext.equals("M4A") || ext.equals("MP3") || ext.equals("WAV")) {
                    styleTag(tag, "AUD", 0xFF1E294A, 0xFF60A5FA);
                } else if (ext.equals("APK")) {
                    styleTag(tag, "APK", 0xFF3B1A2E, 0xFFF472B6);
                } else {
                    styleTag(tag, ext.isEmpty() ? "FILE" : ext, 0xFF1F242D, 0xFFD1D5DB);
                }
                meta.setText(formatSize(f.length()) + " · " + dt);
            }
            return row;
        }
    }

    private void styleTag(TextView tv, String label, int bg, int fg) {
        tv.setText(label.length() > 4 ? label.substring(0, 4) : label);
        tv.setTextColor(fg);
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(bg);
        gd.setCornerRadius(dp(3));
        tv.setBackground(gd);
    }

    private String extOf(String name) {
        int dot = name.lastIndexOf('.');
        if (dot >= 0 && dot + 1 < name.length()) return name.substring(dot + 1).toUpperCase(Locale.ROOT);
        return "";
    }

    private String formatSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format(Locale.US, "%.1f KB", bytes / 1024f);
        if (bytes < 1024L * 1024L * 1024L) return String.format(Locale.US, "%.1f MB", bytes / (1024f * 1024f));
        return String.format(Locale.US, "%.2f GB", bytes / (1024f * 1024f * 1024f));
    }

    private Button makeBtn(String txt, int bg, int fg) {
        Button b = new Button(this);
        b.setText(txt);
        b.setTextColor(fg);
        b.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        b.setAllCaps(false);
        b.setPadding(dp(2), 0, dp(2), 0);
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(bg);
        gd.setCornerRadius(dp(4));
        b.setBackground(gd);
        return b;
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
