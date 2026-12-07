-keepattributes SourceFile,LineNumberTable
-keep class com.ffanalyzer.database.** { *; }
-keepclassmembers class * extends androidx.room.RoomDatabase {
    public ** *Dao();
}
-dontwarn java.lang.invoke.StringConcatFactory
