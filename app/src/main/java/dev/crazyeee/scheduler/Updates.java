package dev.crazyeee.scheduler;

import android.app.*;
import android.app.job.*;
import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import android.provider.Settings;
import android.widget.Toast;
import androidx.core.content.FileProvider;
import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.util.Arrays;
import java.util.concurrent.*;

public class Updates extends JobService {
    private static final String BASE = "https://github.com/crazyeee/scheduler-discord/releases/";
    private static final ExecutorService worker = Executors.newSingleThreadExecutor();
    private Future<?> job;

    static File file(Context c) { return new File(c.getCacheDir(),"updates/latest.apk"); }
    static int version(Context c) {
        try { return c.getPackageManager().getPackageInfo(c.getPackageName(),0).versionCode; }
        catch (PackageManager.NameNotFoundException e) { throw new IllegalStateException(e); }
    }

    static void schedule(Context c) {
        JobScheduler scheduler = c.getSystemService(JobScheduler.class);
        if (scheduler.getPendingJob(77) == null)
            scheduler.schedule(new JobInfo.Builder(77,new ComponentName(c,Updates.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(6*60*60*1000L).setPersisted(true).build());
    }
    static void refresh(Context c) {
        Context app = c.getApplicationContext();
        worker.submit(() -> check(app));
    }
    @Override public boolean onStartJob(JobParameters p) {
        job = worker.submit(() -> { check(this); jobFinished(p,false); });
        return true;
    }
    @Override public boolean onStopJob(JobParameters p) {
        if (job != null) job.cancel(true);
        return false;
    }

    private static InputStream fetch(String path) throws IOException {
        URLConnection conn = new URL(BASE+path).openConnection();
        conn.setConnectTimeout(12000);
        conn.setReadTimeout(20000);
        conn.setUseCaches(false);
        return conn.getInputStream();
    }
    private static boolean valid(Context c, File apk, int code) throws Exception {
        PackageManager pm = c.getPackageManager();
        PackageInfo p = pm.getPackageArchiveInfo(apk.getPath(),PackageManager.GET_SIGNATURES);
        PackageInfo self = pm.getPackageInfo(c.getPackageName(),PackageManager.GET_SIGNATURES);
        return p != null && self.packageName.equals(p.packageName) && code > self.versionCode
            && p.versionCode == code && p.signatures != null && p.signatures.length > 0
            && Arrays.equals(self.signatures,p.signatures);
    }
    static final String STATUS = "updateStatus";
    static void status(Context c, String message) {
        Main.state(c).edit().putString(STATUS,message).apply();
    }
    static void browser(Activity a) {
        try {
            a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(BASE+"latest/download/Discord-Scheduler.apk")));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(a,"No browser available",Toast.LENGTH_SHORT).show();
        }
    }
    static int latest() throws IOException {
        // The first redirect identifies the tag without downloading a release asset.
        HttpURLConnection conn = (HttpURLConnection)new URL(BASE+"latest/download/version.txt").openConnection();
        conn.setInstanceFollowRedirects(false);
        conn.setUseCaches(false);
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(10000);
        try {
            conn.getResponseCode();
            String location = conn.getHeaderField("Location");
            if (location != null && location.startsWith(BASE+"download/v") && location.endsWith("/version.txt")) {
                String tag = location.substring((BASE+"download/v").length(),location.length()-"/version.txt".length());
                if (tag.matches("[0-9]{1,9}")) return Integer.parseInt(tag);
            }
        } finally { conn.disconnect(); }
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(fetch("latest/download/version.txt")))) {
            return Integer.parseInt(reader.readLine().trim());
        }
    }
    private static void check(Context c) {
        File dest = file(c);
        File tmp = new File(dest.getParentFile(),"pending.apk");
        SharedPreferences s = Main.state(c);
        try {
            if (s.getInt("download",0) <= version(c)) {
                dest.delete();
                c.getSystemService(NotificationManager.class).cancel(77);
            }
            status(c,"Checking for updates…");
            int code = latest();
            if (code <= version(c)) {
                status(c,"Up to date");
                return;
            }
            if (dest.isFile() && code == s.getInt("download",0) && valid(c,dest,code)) {
                status(c,"Update 1."+code+" ready");
                return;
            }
            status(c,"Update 1."+code+" available. Downloading…");
            dest.getParentFile().mkdirs();
            try (InputStream in = fetch("download/v"+code+"/Discord-Scheduler.apk");
                 OutputStream out = new FileOutputStream(tmp)) {
                byte[] buf = new byte[32768];
                int total = 0;
                for (int n; (n=in.read(buf)) != -1;) {
                    if ((total += n) > 32*1024*1024 || Thread.currentThread().isInterrupted()) throw new IOException();
                    out.write(buf,0,n);
                }
            }
            if (!valid(c,tmp,code)) {
                status(c,"Update verification failed. Check your installed version and signing key.");
                return;
            }
            Files.move(tmp.toPath(),dest.toPath(),StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);
            s.edit().putInt("download",code).putString(STATUS,"Update 1."+code+" ready").apply();
            NotificationManager nm = c.getSystemService(NotificationManager.class);
            nm.createNotificationChannel(new NotificationChannel("updates","App updates",NotificationManager.IMPORTANCE_DEFAULT));
            nm.notify(77,new Notification.Builder(c,"updates")
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle("Scheduler update ready")
                .setContentText("Open Scheduler and tap Install update.")
                .setContentIntent(Main.action(c,"update")).setAutoCancel(true).build());
        } catch (Exception e) {
            String previous = s.getString(STATUS,"");
            status(c,previous.contains("Downloading") ? previous.split(" available")[0]+" available. Download failed. Retry or use browser." : "Update check failed. Check connection and retry.");
            android.util.Log.w("Updates","Will check again later",e);
        } finally { tmp.delete(); }
    }

    static void install(Activity a) {
        try {
            File apk = file(a);
            if (!valid(a,apk,Main.state(a).getInt("download",0))) throw new IOException();
            if (!a.getPackageManager().canRequestPackageInstalls()) {
                a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:"+a.getPackageName())));
                return;
            }
            Uri uri = FileProvider.getUriForFile(a,a.getPackageName()+".updates",apk);
            a.startActivity(new Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri,"application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
        } catch (Exception e) {
            Toast.makeText(a,"Unable to open the verified update.",Toast.LENGTH_LONG).show();
        }
    }
}
