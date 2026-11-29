# Keep only verified Samsung Health Data SDK AIDL, Parcelable, Error, and Gson transport types.
# Public sdkStub builds ignore missing classes cleanly without broad wildcards (INV-28).
-dontwarn com.samsung.android.sdk.health.data.**

-keep class com.samsung.android.sdk.health.data.HealthDataService { *; }
-keep interface com.samsung.android.sdk.health.data.HealthDataStore { *; }
-keep interface com.samsung.android.sdk.health.data.DeviceManager { *; }
-keep class com.samsung.android.sdk.health.data.device.** { *; }
-keep class com.samsung.android.sdk.health.data.error.** { *; }
-keep class com.samsung.android.sdk.health.data.permission.** { *; }
-keep class com.samsung.android.sdk.health.data.data.** { *; }
-keep class com.samsung.android.sdk.health.data.request.** { *; }
-keep class com.samsung.android.sdk.health.data.response.** { *; }
-keep class com.samsung.android.sdk.health.data.** implements android.os.Parcelable {
    public static final android.os.Parcelable$Creator *;
}
-keep interface com.samsung.android.sdk.health.data.internal.** { *; }
-keep class com.samsung.android.sdk.health.data.internal.** { *; }
