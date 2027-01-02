# PlayForge R8/ProGuard rules (release).
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*,SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Firestore đọc/ghi CareerCloudProfile bằng reflection
-keep class com.example.data.CareerCloudProfile { *; }
-keep class com.example.data.CloudProfileState { *; }
-keepclassmembers class com.example.data.CareerCloudProfile {
    <init>(...);
    <fields>;
}
