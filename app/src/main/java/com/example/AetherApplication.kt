package com.example

import android.app.Application
import com.example.data.AppDatabase
import com.example.data.VideoRepository
import com.example.media.PlayerManager
import com.example.viewmodel.PlayerViewModel
import com.example.viewmodel.VideoViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.android.ext.koin.androidContext
import org.koin.android.ext.koin.androidLogger
import org.koin.androidx.viewmodel.dsl.viewModel
import org.koin.core.context.startKoin
import org.koin.dsl.module

class AetherApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidLogger()
            androidContext(this@AetherApplication)
            modules(appModule)
        }
    }
}

val appModule = module {
    single<CoroutineScope> { CoroutineScope(SupervisorJob() + Dispatchers.IO) }

    single { AppDatabase.getDatabase(androidContext()) }
    single { get<AppDatabase>().videoDao() }
    single { get<AppDatabase>().pdfDao() }
    single { get<AppDatabase>().videoShotDao() }
    single { get<AppDatabase>().videoNoteDao() }
    single { get<AppDatabase>().pdfAnnotationDao() }
    single { get<AppDatabase>().subjectMetaDao() }
    single { get<AppDatabase>().aiChatMessageDao() }

    single {
        VideoRepository(
            context = androidContext(),
            database = get(),
            videoDao = get(),
            pdfDao = get(),
            videoShotDao = get(),
            videoNoteDao = get(),
            pdfAnnotationDao = get(),
            subjectMetaDao = get(),
            aiChatMessageDao = get()
        )
    }

    factory { PlayerManager(androidContext()) }

    viewModel { VideoViewModel(repository = get(), appScope = get()) }
    viewModel { PlayerViewModel(repository = get(), playerManager = get(), appScope = get()) }
}
