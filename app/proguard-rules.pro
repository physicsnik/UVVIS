# ProGuard Rules for UV/Vis Atlas Release Build

# Room Database Keep Rules
-keepclassmembers class * extends androidx.room.RoomDatabase {
    <init>();
}
-keep class * extends androidx.room.RoomDatabase
-keep class ch.psi.uvvis.data.** { *; }
-dontwarn androidx.room.paging.**
