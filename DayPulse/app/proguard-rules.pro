# ProGuard / R8 rules for DayPulse Release Build

# Keep Room Database, DAOs, Entities, TypeConverters, and Enums
-keep class com.daypulse.app.data.** { *; }
-keep class * extends androidx.room.RoomDatabase
-keepclassmembers enum com.daypulse.app.data.model.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Keep Glance Widgets, ActionCallbacks (instantiated via reflection), Receivers, and Config Activities
-keep class com.daypulse.app.widget.** { *; }
-keep class * implements androidx.glance.appwidget.action.ActionCallback {
    public <init>();
}

# Keep Reminder BroadcastReceivers and Schedulers
-keep class com.daypulse.app.reminder.** { *; }

# Keep Local Wi-Fi & Bluetooth P2P Messaging Service & Manager
-keep class com.daypulse.app.messaging.** { *; }

# Keep ViewModel subclasses
-keep class * extends androidx.lifecycle.ViewModel {
    <init>(...);
}
