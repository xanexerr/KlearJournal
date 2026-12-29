# Keep UniFFI / JNA bindings
-keep class com.sun.jna.** { *; }
-keep class * implements com.sun.jna.** { *; }
-keep class uniffi.journal_core.** { *; }
-keepclassmembers class uniffi.journal_core.** { *; }
-keep class com.klearjournal.core.rustbridge.** { *; }

# Keep Room entities & DAOs
-keep class com.klearjournal.core.data.local.** { *; }

# Keep WorkManager worker and Home Screen Widget receiver
-keep class com.klearjournal.core.data.reminder.DailyReminderWorker { *; }
-keep class com.klearjournal.app.JournalWidgetProvider { *; }

# Keep AndroidX DataStore Preferences protobuf fields under R8 full mode
-keepclassmembers class * extends androidx.datastore.preferences.protobuf.GeneratedMessageLite {
    <fields>;
}

-dontwarn java.awt.**
-dontwarn javax.swing.**
-dontwarn com.sun.jna.**
