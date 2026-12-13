# Proguard / R8 rules for GitSyncer
-keepattributes Signature, *Annotation*, EnclosingMethod, InnerClasses

# Gson & Serialization Models
-keep class de.fisch981.gitsyncer.model.** { *; }
-keep class de.fisch981.gitsyncer.data.GitHubUser { *; }
-keep class de.fisch981.gitsyncer.data.GitHubRepo { *; }
-keep class de.fisch981.gitsyncer.data.GitHubRelease { *; }
-keep class de.fisch981.gitsyncer.data.GitHubReleaseAsset { *; }
-keep class com.google.gson.reflect.TypeToken { *; }
-keep class * extends com.google.gson.reflect.TypeToken

# WorkManager Worker
-keep class de.fisch981.gitsyncer.sync.GitSyncWorker { *; }

# JGit, JSch, BouncyCastle & SLF4J
-keep class org.eclipse.jgit.** { *; }
-keep class com.jcraft.jsch.** { *; }
-keep class org.bouncycastle.** { *; }
-keepclassmembers class * {
    @org.eclipse.jgit.annotations.* <fields>;
    @org.eclipse.jgit.annotations.* <methods>;
}

-dontwarn org.eclipse.jgit.**
-dontwarn com.jcraft.jsch.**
-dontwarn org.bouncycastle.**
-dontwarn org.slf4j.**
-dontwarn java.lang.management.**
-dontwarn javax.naming.**
-dontwarn javax.security.**
-dontwarn org.ietf.jgss.**
-dontwarn java.awt.**
-dontwarn javax.swing.**
-dontwarn com.googlecode.javaewah.**
