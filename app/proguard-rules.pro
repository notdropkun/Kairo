# Keep Room, Services, NotificationListener, and AppWidgets intact in R8 Release builds
-keepclassmembers class * extends androidx.room.RoomDatabase {
    public <init>();
}
-keep class com.kairos.app.widget.** { *; }
-keep class com.kairos.app.focus.KairosMediaListenerService { *; }
-keep class com.kairos.app.focus.FocusTimerService { *; }
-keepclassmembers class * extends android.appwidget.AppWidgetProvider {
    public <init>();
    public void on*(...);
}
