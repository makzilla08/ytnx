package com.ytnx.app

import android.app.Application
import android.content.ComponentCallbacks2
import android.content.res.Configuration
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.request.crossfade
import com.ytnx.app.data.YtnxStore

/**
 * ตั้งค่าโหลดรูปให้ประหยัดแรม (มือถือเครื่องเล็กอยู่ได้นานขึ้น)
 * - memory cache จำกัด 12% ของแรมแอป (ค่าเริ่มต้น Coil = 25%)
 * - disk cache 64 MB ไม่ให้กินพื้นที่เครื่อง
 * - ไม่ crossfade (ลดเฟรม/แรมตอนเลื่อนฟีดบนทีวี)
 */
class YtnxApp : Application() {

    override fun onCreate() {
        super.onCreate()
        YtnxStore.init(this)
        SingletonImageLoader.setSafe { context ->
            ImageLoader.Builder(context)
                .crossfade(false)
                .memoryCache {
                    MemoryCache.Builder()
                        .maxSizePercent(context, 0.12)
                        .build()
                }
                .diskCache {
                    DiskCache.Builder()
                        .directory(context.cacheDir.resolve("image_cache"))
                        .maxSizeBytes(64L * 1024 * 1024)
                        .build()
                }
                .build()
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            // แรมตึง: คืนแคชรูปก่อน ไม่งั้นระบบอาจฆ่า process ระหว่างเล่นวิดีโอ
            SingletonImageLoader.get(this).memoryCache?.clear()
        }
        if (level >= ComponentCallbacks2.TRIM_MEMORY_COMPLETE) {
            YtnxStore.clearFeedCache()
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
    }
}
