# Project-specific R8 rules.

# Sign in with Google (Credential Manager): the Play Services provider is loaded by reflection.
-if class androidx.credentials.CredentialManager
-keep class androidx.credentials.playservices.** { *; }

# Crashlytics: readable stack traces (the mapping file is uploaded by the Crashlytics plugin).
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# WorkManager workers and the alarm receiver are created by class name from the manifest/WorkManager.
-keep class com.soymeksika.app.push.EventStartWorker { <init>(...); }
-keep class com.soymeksika.app.push.EventStartReceiver { <init>(); }
