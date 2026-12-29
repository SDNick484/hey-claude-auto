package io.github.sdnick484.heyclaude.car

import android.content.Intent
import androidx.car.app.CarAppService
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.SessionInfo
import androidx.car.app.validation.HostValidator
import io.github.sdnick484.heyclaude.R

/** The entry Android Auto binds to when Hey Claude is opened on the car screen. */
class ClaudeCarAppService : CarAppService() {
    // Only Android Auto, by its signing certificates (res/values/car_hosts.xml). Never allow-all.
    override fun createHostValidator(): HostValidator =
        HostValidator.Builder(applicationContext)
            .addAllowedHosts(R.array.car_hosts)
            .build()

    override fun onCreateSession(sessionInfo: SessionInfo): Session = object : Session() {
        override fun onCreateScreen(intent: Intent): Screen = ClaudeScreen(carContext)
    }
}
