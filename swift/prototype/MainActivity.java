package org.swiftlauncher;
import android.app.*;import android.os.*;import android.content.*;import android.content.pm.*;import android.graphics.Color;import android.media.AudioManager;import android.view.*;import android.widget.*;import android.webkit.*;import android.location.*;import android.net.Uri;
public class MainActivity extends Activity {
 LinearLayout root; WebView map; LocationManager lm; boolean maps=false;
 final LocationListener listener=new LocationListener(){public void onLocationChanged(Location l){if(map!=null)map.loadUrl("https://www.openstreetmap.org/?mlat="+l.getLatitude()+"&mlon="+l.getLongitude()+"#map=16/"+l.getLatitude()+"/"+l.getLongitude());}public void onProviderEnabled(String p){}public void onProviderDisabled(String p){}public void onStatusChanged(String p,int s,Bundle b){}};
 public void onCreate(Bundle b){super.onCreate(b);getWindow().addFlags(128);lm=(LocationManager)getSystemService(LOCATION_SERVICE);home(false);}
 LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(1);l.setPadding(12,12,12,12);return l;}
 void button(LinearLayout l,String s,Runnable r){Button b=new Button(this);b.setText(s);b.setAllCaps(false);l.addView(b);b.setOnClickListener(v->r.run());}
 void media(int k){AudioManager a=(AudioManager)getSystemService(AUDIO_SERVICE);a.dispatchMediaKeyEvent(new KeyEvent(0,k));a.dispatchMediaKeyEvent(new KeyEvent(1,k));}
 void open(Intent i){try{startActivity(i);}catch(Exception e){Toast.makeText(this,"App unavailable",0).show();}}
 void home(boolean m){stopMap();maps=m;root=new LinearLayout(this);root.setBackgroundColor(0xff101820);setContentView(root);
 LinearLayout left=column();left.setBackgroundColor(0xff243142);root.addView(left,new LinearLayout.LayoutParams(0,-1,3));
 TextClock clock=new TextClock(this);clock.setFormat24Hour("HH:mm");clock.setFormat12Hour("HH:mm");clock.setTextSize(36);left.addView(clock);
 TextClock date=new TextClock(this);date.setFormat24Hour("EEE, dd MMM");date.setFormat12Hour("EEE, dd MMM");left.addView(date);
 TextView label=new TextView(this);label.setText("MUSIC");label.setTextSize(20);left.addView(label);
 LinearLayout keys=new LinearLayout(this);left.addView(keys);button(keys,"⏮",()->media(88));button(keys,"⏯",()->media(85));button(keys,"⏭",()->media(87));
 button(left,m?"Home":"Maps",()->home(!m));
 LinearLayout right=column();root.addView(right,new LinearLayout.LayoutParams(0,-1,7));
 if(m){button(right,"My location",()->locate());map=new WebView(this);map.getSettings().setJavaScriptEnabled(true);map.getSettings().setDomStorageEnabled(true);map.setWebViewClient(new WebViewClient());right.addView(map,new LinearLayout.LayoutParams(-1,0,1));map.loadUrl("https://www.openstreetmap.org/");}
 else{TextView title=new TextView(this);title.setText("SWIFT • DRIVE");title.setTextSize(32);right.addView(title);button(right,"Navigation",()->home(true));button(right,"Apps",()->apps());button(right,"Bluetooth",()->open(new Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)));button(right,"Phone",()->open(new Intent(Intent.ACTION_DIAL)));button(right,"Settings",()->open(new Intent(android.provider.Settings.ACTION_SETTINGS)));}}
 void apps(){java.util.List<ResolveInfo> a=getPackageManager().queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0);String[] names=new String[a.size()];for(int i=0;i<a.size();i++)names[i]=a.get(i).loadLabel(getPackageManager()).toString();new AlertDialog.Builder(this).setTitle("Apps").setItems(names,(d,i)->{ResolveInfo x=a.get(i);open(new Intent(Intent.ACTION_MAIN).setClassName(x.activityInfo.packageName,x.activityInfo.name));}).show();}
 void locate(){if(checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{android.Manifest.permission.ACCESS_FINE_LOCATION,android.Manifest.permission.ACCESS_COARSE_LOCATION},1);return;}try{lm.requestSingleUpdate(LocationManager.GPS_PROVIDER,listener,getMainLooper());Toast.makeText(this,"Waiting for GPS",0).show();}catch(Exception e){Toast.makeText(this,"GPS unavailable",0).show();}}
 public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);if(r==1&&g.length>0&&g[0]==0&&maps)locate();}
 void stopMap(){if(lm!=null)lm.removeUpdates(listener);if(map!=null){map.stopLoading();map.destroy();map=null;}}
 @Override public void onBackPressed(){if(maps)home(false);}
 @Override protected void onDestroy(){stopMap();super.onDestroy();}
}
