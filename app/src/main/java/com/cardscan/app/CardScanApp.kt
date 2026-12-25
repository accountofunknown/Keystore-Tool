package com.cardscan.app

import android.app.Application
import com.cardscan.app.data.db.CardScanDatabase
import com.cardscan.app.data.repository.CardScanRepository

class CardScanApp : Application() {
    lateinit var database: CardScanDatabase
        private set
    lateinit var repository: CardScanRepository
        private set

    override fun onCreate() {
        super.onCreate()
        database = CardScanDatabase.build(this)
        repository = CardScanRepository(database)
    }
}
