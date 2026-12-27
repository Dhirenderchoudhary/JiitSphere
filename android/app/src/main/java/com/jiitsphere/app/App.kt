package com.jiitsphere.app

import android.app.Application
import com.jiitsphere.app.core.AuthState
import com.jiitsphere.app.core.EncryptedStore
import com.jiitsphere.app.core.JiitService

class App : Application() {
    lateinit var service: JiitService
        private set
    lateinit var auth: AuthState
        private set

    override fun onCreate() {
        super.onCreate()
        service = JiitService()
        auth = AuthState(EncryptedStore(this), service)
    }
}
