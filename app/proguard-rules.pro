# Room instantiates the generated WorkManager database by name before MainActivity.
-keep class androidx.work.impl.WorkDatabase_Impl {
    public <init>();
}
