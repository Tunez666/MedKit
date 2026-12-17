package com.tunez.medkit

import android.app.Application
import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.*
import androidx.room.Room
import com.tunez.medkit.data.*
import dagger.*
import dagger.hilt.*
import dagger.hilt.android.*
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.components.SingletonComponent
import java.time.*
import javax.inject.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

val Context.prefs by preferencesDataStore("intro")
val completed = booleanPreferencesKey("done")

@HiltAndroidApp
class App : Application(), androidx.work.Configuration.Provider {
    override val workManagerConfiguration: androidx.work.Configuration
        get() = androidx.work.Configuration.Builder().build()

    override fun onCreate() {
        super.onCreate()
        androidx.work.WorkManager.getInstance(this)
            .enqueueUniquePeriodicWork(
                "audit",
                androidx.work.ExistingPeriodicWorkPolicy.KEEP,
                androidx.work.PeriodicWorkRequest.Builder(
                        Audit::class.java,
                        12,
                        java.util.concurrent.TimeUnit.HOURS,
                    )
                    .build(),
            )
    }
}

@dagger.Module
@InstallIn(SingletonComponent::class)
object Dependencies {
    @Provides
    @Singleton
    fun db(app: Application) =
        Room.databaseBuilder(app, Cabinet::class.java, "medkit.db")
            .addMigrations(migration1To2)
            .build()

    @Provides fun clock(): Clock = Clock.systemUTC()
}

@HiltViewModel
class MainModel @Inject constructor(val app: Application, val repo: Repository) : ViewModel() {
    val intro =
        app.prefs.data
            .map { it[completed] != true }
            .stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val data =
        repo.snapshots
            .filter { it.preferencesRow.isNotEmpty() }
            .stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val messages = MutableSharedFlow<Int>()
    val time =
        flow {
                while (true) {
                    emit(repo.now())
                    delay(15000)
                }
            }
            .stateIn(viewModelScope, SharingStarted.Eagerly, repo.now())

    fun tutorial(show: Boolean) {
        viewModelScope.launch { app.prefs.edit { it[completed] = !show } }
    }

    fun run(success: () -> Unit = {}, failure: () -> Unit = {}, action: Changes.() -> Unit) {
        viewModelScope.launch {
            val planned =
                try {
                    withContext(Dispatchers.IO + NonCancellable) { Alerts.save(app, repo, action) }
                } catch (e: Exception) {
                    failure()
                    messages.emit(R.string.invalid)
                    return@launch
                }
            success()
            if (!planned) messages.emit(R.string.sync_error)
        }
    }

    fun reconcile() {
        viewModelScope.launch(Dispatchers.IO) { Alerts.reconcile(app, repo) }
    }

    init {
        run { initializeDevice(app) }
    }
}

fun Changes.initializeDevice(context: Context) =
    initialize(
        context.getString(R.string.me),
        context.resources.getStringArray(R.array.first_categories).toList(),
    )
