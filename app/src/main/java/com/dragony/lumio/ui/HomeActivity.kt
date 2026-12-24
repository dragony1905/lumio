package com.dragony.lumio.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.text.format.DateFormat
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.dragony.lumio.LumioModule
import com.dragony.lumio.Modules
import com.dragony.lumio.R
import com.dragony.lumio.core.account.LumioAccount
import java.util.Calendar
import java.util.Date

/** Lumio's home: a greeting and a glass grid of every module. */
class HomeActivity : LumioActivity() {

    private lateinit var greeting: TextView
    private lateinit var date: TextView
    private lateinit var account: View
    private lateinit var accountIcon: View
    private lateinit var accountInitial: TextView

    private val accountListener = LumioAccount.Listener { updateAccount() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.lumio_activity_home)

        val root = findViewById<View>(R.id.lumio_home_root)
        val header = findViewById<View>(R.id.lumio_home_header)
        val grid = findViewById<RecyclerView>(R.id.lumio_home_grid)
        val settings = findViewById<View>(R.id.lumio_home_settings)
        greeting = findViewById(R.id.lumio_home_greeting)
        date = findViewById(R.id.lumio_home_date)

        settings.background = LumioGlass.circle(this)
        settings.pressSpring(0.88f)
        settings.setOnClickListener { startActivity(Intent(this, SettingsActivity::class.java)) }

        account = findViewById(R.id.lumio_home_account)
        accountIcon = findViewById(R.id.lumio_home_account_icon)
        accountInitial = findViewById(R.id.lumio_home_account_initial)
        account.background = LumioGlass.circle(this)
        accountInitial.background = LumioAccountUi.avatar(this)
        account.pressSpring(0.88f)
        account.setOnClickListener { startActivity(Intent(this, AccountActivity::class.java)) }
        LumioAccount.addListener(accountListener)

        val columns = (resources.configuration.screenWidthDp / 180).coerceAtLeast(2)
        grid.layoutManager = GridLayoutManager(this, columns)
        grid.adapter = ModuleAdapter(Modules.all) { open(it) }

        val headerPad = dp(20)
        val gridPad = dp(14)
        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout(),
            )
            header.updatePadding(
                left = bars.left + headerPad,
                top = bars.top + dp(16),
                right = bars.right + headerPad,
            )
            grid.updatePadding(
                left = bars.left + gridPad,
                right = bars.right + gridPad,
                bottom = bars.bottom + dp(24),
            )
            insets
        }

        if (savedInstanceState == null) {
            header.alpha = 0f
            header.translationY = dpf(10f)
            header.animate().alpha(1f).translationY(0f).setDuration(420L)
                .setInterpolator(DecelerateInterpolator(2f)).start()
        }
    }

    override fun onResume() {
        super.onResume()
        // The time of day may have changed while Lumio was in the background
        greeting.setText(greetingRes())
        date.text = todayText()
        updateAccount()
    }

    override fun onDestroy() {
        LumioAccount.removeListener(accountListener)
        super.onDestroy()
    }

    /** The header's account button: the username initial when signed in, a person icon when not. */
    private fun updateAccount() {
        val name = LumioAccount.username(this)
        val letter = if (name != null) LumioAccountUi.initial(this, name) ?: "O" else null
        accountInitial.isVisible = letter != null
        accountIcon.isVisible = letter == null
        accountInitial.text = letter ?: ""
        account.contentDescription = if (name.isNullOrBlank()) {
            getString(R.string.lumio_cd_account)
        } else {
            getString(R.string.lumio_cd_account) + ", " + name
        }
    }

    private fun open(module: LumioModule) {
        try {
            startActivity(module.open(this))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, R.string.lumio_open_failed, Toast.LENGTH_SHORT).show()
        } catch (e: SecurityException) {
            Toast.makeText(this, R.string.lumio_open_failed, Toast.LENGTH_SHORT).show()
        }
    }

    @StringRes
    private fun greetingRes(): Int = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
        in 5..11 -> R.string.lumio_greeting_morning
        in 12..17 -> R.string.lumio_greeting_day
        in 18..21 -> R.string.lumio_greeting_evening
        else -> R.string.lumio_greeting_night
    }

    /** For example "Perşembe, 24 Aralık" / "Thursday, December 24", in the app's language. */
    private fun todayText(): String {
        val locale = resources.configuration.locales[0]
        val pattern = DateFormat.getBestDateTimePattern(locale, "EEEEdMMMM")
        return java.text.SimpleDateFormat(pattern, locale).format(Date())
    }
}
