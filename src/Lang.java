package local.track.speed;

import android.content.Context;
import android.content.res.Configuration;
import java.util.Locale;

/** Scope the selected language to Track Speed, without changing system settings. */
final class Lang {
    private static final String KEY = "ui_language";
    private Lang() {}

    static boolean chinese(Context context) {
        String choice = context.getSharedPreferences("Main", Context.MODE_PRIVATE).getString(KEY, "");
        if (choice.isEmpty()) choice = context.getResources().getConfiguration().getLocales().get(0).getLanguage();
        return choice.equals("zh");
    }

    static Context context(Context base) {
        Configuration local = new Configuration(base.getResources().getConfiguration());
        local.setLocale(chinese(base) ? Locale.SIMPLIFIED_CHINESE : Locale.ENGLISH);
        return base.createConfigurationContext(local);
    }

    static void toggle(Context context) {
        context.getSharedPreferences("Main", Context.MODE_PRIVATE).edit()
                .putString(KEY, chinese(context) ? "en" : "zh").apply();
    }
}
