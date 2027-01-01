package org.swiftlauncher.host;

import android.app.AlertDialog;
import android.content.Intent;
import android.provider.Settings;
import android.widget.*;
import java.util.*;
import org.swiftlauncher.core.*;
import static org.swiftlauncher.core.Preferences.Key.*;
import static org.swiftlauncher.core.Preferences.Option.*;

final class Options {
    private final Dashboard host;
    private final Preferences prefs;
    Options(Dashboard host) { this.host = host; prefs = host.prefs; }
    private AlertDialog.Builder dialog(String title) {
        return new AlertDialog.Builder(host).setTitle(title).setNegativeButton("Cancel", null);
    }

    void show() {
        String[] rows = {"Default launcher", "GPS · " + host.diagnostics, "Android permissions",
                "Notification access", "Music app", "Saved home", "Weather & AQI",
                "Google Maps compatibility", "Car image", "Switch day/night", "Accent color",
                "Smooth gauge · " + prefs.get(SMOOTH), "Android settings", "Version & licenses", "Reset"};
        dialog("Swift Launcher Pro").setItems(rows, (d,i) -> {
            switch (i) {
                case 0: host.open(new Intent(Settings.ACTION_HOME_SETTINGS)); break;
                case 1: host.location(); break;
                case 2: host.open(Access.appSettings(host)); break;
                case 3: host.open(Access.mediaSettings()); break;
                case 4: drawer(MUSIC); break;
                case 5: edit(HOME); break;
                case 6: weather(); break;
                case 7: dialog("Maps diagnostics").setMessage(host.maps.diagnostics()).show(); break;
                case 8: host.chooseImage(); break;
                case 9: prefs.set(NIGHT,!prefs.get(NIGHT)); host.render(false); break;
                case 10:
                    dialog("Accent").setItems(new String[]{"Blue","Teal","Amber"}, (a,j) -> {
                        prefs.set(ACCENT,new String[]{"#29aaff","#00c8ad","#ffac36"}[j]);
                        host.render(false);
                    }).show();
                    break;
                case 11: prefs.set(SMOOTH,!prefs.get(SMOOTH)); break;
                case 12: host.open(new Intent(Settings.ACTION_SETTINGS)); break;
                case 13:
                    dialog("Swift Launcher Pro 0.2").setMessage("Native Android framework. No bundled third-party libraries. "
                            + "Weather by Open-Meteo (open-meteo.com), air quality by CAMS via Open-Meteo. "
                            + "Data licensed CC BY 4.0. Rounded coordinates shared only when enabled.")
                            .setPositiveButton("Licenses", (a,b) -> host.open(new Intent(Intent.ACTION_VIEW,
                                    android.net.Uri.parse("https://open-meteo.com/en/terms")))).show();
                    break;
                case 14:
                    dialog("Clear preferences, favorites and weather cache?")
                            .setPositiveButton("Reset", (a,b) -> {
                                host.releaseImage();
                                host.weather.clear();
                                prefs.reset();
                                host.render(false);
                            }).show();
                    break;
            }
        }).show();
    }

    void weather() {
        dialog("Open-Meteo · personal use").setMessage("Send GPS coordinates rounded to 0.01° "
                + "or a fixed location to Open-Meteo for weather and air quality.")
                .setPositiveButton("GPS", (d,i) -> {
                    prefs.set(LOCATION, "");
                    prefs.set(WEATHER,true);
                    host.resumeCore();
                    if (!Access.precise(host)) host.location();
                }).setNeutralButton("Fixed", (d,i) -> edit(LOCATION))
                .setNegativeButton("Disable", (d,i) -> {
                    prefs.set(WEATHER,false);
                    host.weather.clear();
                    host.resumeCore();
                }).show();
    }

    void edit(Preferences.Key key) {
        EditText field = new EditText(host);
        field.setSingleLine();
        field.setText(prefs.get(key));
        dialog(key == HOME ? "Home address" : "Latitude,longitude").setView(field)
                .setPositiveButton("Save", (d,i) -> {
                    String value = field.getText().toString().trim();
                    if (key == LOCATION) {
                        if (!Weather.valid(value)) { host.toast("Enter valid coordinates"); return; }
                        prefs.set(WEATHER,true);
                    }
                    prefs.set(key,value);
                    host.render(false);
                }).show();
    }

    void drawer(Preferences.Key slot) {
        host.worker.execute(() -> {
            List<Apps.Entry> entries = host.apps.installed();
            host.runOnUiThread(() -> {
                if (host.isDestroyed() || host.isFinishing()) return;
                List<Apps.Entry> visible = new ArrayList<>(entries);
                LinearLayout panel = new LinearLayout(host);
                panel.setOrientation(LinearLayout.VERTICAL);
                SearchView search = new SearchView(host);
                search.setIconifiedByDefault(false);
                search.setQueryHint("Search apps");
                panel.addView(search);
                ListView list = new ListView(host);
                panel.addView(list);
                ArrayAdapter<Apps.Entry> adapter = new ArrayAdapter<Apps.Entry>(host,
                        android.R.layout.simple_list_item_1, visible) {
                    @Override public android.view.View getView(int index, android.view.View recycled,
                            android.view.ViewGroup parent) {
                        TextView row = (TextView) super.getView(index,recycled,parent);
                        Apps.Entry entry = getItem(index);
                        row.setText((prefs.favorite(entry.id) ? "★  " : "") + entry.name);
                        android.graphics.drawable.Drawable icon = entry.info.loadIcon(host.getPackageManager());
                        icon.setBounds(0,0,40,40);
                        row.setCompoundDrawables(icon,null,null,null);
                        row.setCompoundDrawablePadding(16);
                        return row;
                    }
                };
                list.setAdapter(adapter);
                search.setOnQueryTextListener(new SearchView.OnQueryTextListener() {
                    public boolean onQueryTextSubmit(String text) { return true; }
                    public boolean onQueryTextChange(String text) {
                        visible.clear();
                        for (Apps.Entry e : entries)
                            if (e.name.toLowerCase(Locale.ROOT).contains(text.toLowerCase(Locale.ROOT))) visible.add(e);
                        adapter.notifyDataSetChanged();
                        return true;
                    }
                });
                AlertDialog.Builder builder = dialog(slot == null ? "Hold to favorite" : "Assign " + slot);
                if (slot != null) builder.setNeutralButton("Use default", (d,i) -> {
                    prefs.set(slot,"");
                    host.resumeCore();
                });
                AlertDialog window = builder.setView(panel).show();
                list.setOnItemLongClickListener((p,v,i,id) -> {
                    prefs.toggle(visible.get(i).id);
                    adapter.notifyDataSetChanged();
                    return true;
                });
                list.setOnItemClickListener((p,v,i,id) -> {
                    window.dismiss();
                    String target = visible.get(i).id;
                    if (slot != null) {
                        prefs.set(slot,target);
                        host.resumeCore();
                    } else if (!host.apps.launch(target)) host.toast("Unavailable or restricted in motion");
                });
            });
        });
    }
}
