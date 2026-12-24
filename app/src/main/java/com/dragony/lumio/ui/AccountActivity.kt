package com.dragony.lumio.ui

import android.graphics.Color
import android.os.Bundle
import android.os.CancellationSignal
import android.text.Editable
import android.text.TextWatcher
import android.text.method.HideReturnsTransformationMethod
import android.text.method.PasswordTransformationMethod
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import androidx.annotation.StringRes
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import com.dragony.lumio.R
import com.dragony.lumio.core.account.LumioAccount
import com.dragony.lumio.core.account.LumioAccount.ErrorKind

/**
 * The shared Lumio / ORBİT account: sign in, create an account or continue with Google when
 * signed out; a profile card and sign out when signed in.
 */
class AccountActivity : LumioActivity() {

    private lateinit var signedOutBox: View
    private lateinit var signedInBox: View

    private lateinit var modeControl: LumioSegmentedControl
    private lateinit var usernameField: View
    private lateinit var usernameInput: EditText
    private lateinit var passwordField: View
    private lateinit var passwordInput: EditText
    private lateinit var eye: View
    private lateinit var eyeIcon: ImageView
    private lateinit var rulesText: TextView
    private lateinit var errorText: TextView
    private lateinit var primary: View
    private lateinit var primaryLabel: TextView
    private lateinit var primarySpinner: LumioSpinner
    private lateinit var google: View
    private lateinit var googleContent: View
    private lateinit var googleSpinner: LumioSpinner

    private lateinit var avatarLetter: TextView
    private lateinit var nameText: TextView
    private lateinit var googleChip: View
    private lateinit var signOut: View
    private lateinit var signOutContent: View
    private lateinit var signOutSpinner: LumioSpinner

    private var registerMode = false
    private var passwordVisible = false

    /** The button that shows a spinner right now, or null when idle. */
    private var busyButton: View? = null
    private var googleSignal: CancellationSignal? = null

    /** Whether the signed-in card was showing at the last [render]. */
    private var shownSignedIn: Boolean? = null

    private val accountListener = LumioAccount.Listener { render() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.lumio_activity_account)

        signedOutBox = findViewById(R.id.lumio_account_signed_out)
        signedInBox = findViewById(R.id.lumio_account_signed_in)
        modeControl = findViewById(R.id.lumio_account_mode)
        usernameField = findViewById(R.id.lumio_account_username_field)
        usernameInput = findViewById(R.id.lumio_account_username)
        passwordField = findViewById(R.id.lumio_account_password_field)
        passwordInput = findViewById(R.id.lumio_account_password)
        eye = findViewById(R.id.lumio_account_eye)
        eyeIcon = findViewById(R.id.lumio_account_eye_icon)
        rulesText = findViewById(R.id.lumio_account_rules)
        errorText = findViewById(R.id.lumio_account_error)
        primary = findViewById(R.id.lumio_account_primary)
        primaryLabel = findViewById(R.id.lumio_account_primary_label)
        primarySpinner = findViewById(R.id.lumio_account_primary_spinner)
        google = findViewById(R.id.lumio_account_google)
        googleContent = findViewById(R.id.lumio_account_google_content)
        googleSpinner = findViewById(R.id.lumio_account_google_spinner)
        avatarLetter = findViewById(R.id.lumio_account_avatar_letter)
        nameText = findViewById(R.id.lumio_account_name)
        googleChip = findViewById(R.id.lumio_account_google_chip)
        signOut = findViewById(R.id.lumio_account_sign_out)
        signOutContent = findViewById(R.id.lumio_account_sign_out_content)
        signOutSpinner = findViewById(R.id.lumio_account_sign_out_spinner)

        val textPrimary = attrColor(R.attr.lumio_textPrimary, Color.BLACK)

        // Back
        val back = findViewById<View>(R.id.lumio_account_back)
        back.background = LumioGlass.circle(this)
        back.pressSpring(0.88f)
        back.setOnClickListener { finish() }

        // Glass surfaces
        findViewById<View>(R.id.lumio_account_form_card).background = LumioGlass.card(this, 28f)
        findViewById<View>(R.id.lumio_account_profile_card).background = LumioGlass.card(this, 28f)
        findViewById<View>(R.id.lumio_account_avatar).background = LumioAccountUi.avatar(this)
        val line = LumioAccountUi.hairline(this)
        findViewById<View>(R.id.lumio_account_or_line_1).setBackgroundColor(line)
        findViewById<View>(R.id.lumio_account_or_line_2).setBackgroundColor(line)
        googleChip.background = LumioAccountUi.pill(
            this,
            attrColor(R.attr.lumio_trackFill, 0x12000000),
            16f,
            attrColor(R.attr.lumio_glassStroke, Color.TRANSPARENT),
        )

        setupForm()

        primary.background = LumioAccountUi.gradientButton(this, 18f)
        primary.pressSpring(0.97f)
        primary.setOnClickListener { submit() }

        google.background = LumioGlass.card(this, 18f)
        google.pressSpring(0.97f)
        google.setOnClickListener { startGoogle() }
        googleSpinner.color = textPrimary

        signOut.background = LumioGlass.card(this, 18f)
        signOut.pressSpring(0.97f)
        signOut.setOnClickListener { confirmSignOut() }
        signOutSpinner.color = getColor(R.color.lumio_danger)

        // Edge-to-edge, and keep the form above the keyboard
        val scroll = findViewById<View>(R.id.lumio_account_scroll)
        val content = findViewById<View>(R.id.lumio_account_content)
        val side = dp(16)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById<View>(R.id.lumio_account_root)) { _, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout(),
            )
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            scroll.updatePadding(top = bars.top, bottom = maxOf(bars.bottom, ime.bottom))
            content.updatePadding(left = bars.left + side, right = bars.right + side)
            insets
        }

        LumioAccount.addListener(accountListener)
        render()

        // Bring the username and the Google flag up to date; a dead session signs out here
        if (LumioAccount.isSignedIn(this)) {
            LumioAccount.fetchInfo(this) { result ->
                if (isFinishing || isDestroyed) return@fetchInfo
                render()
                val e = result.exceptionOrNull() as? LumioAccount.AccountException
                if (e?.kind == ErrorKind.SIGNED_OUT) showError(R.string.lumio_account_err_session)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    override fun onDestroy() {
        LumioAccount.removeListener(accountListener)
        googleSignal?.cancel()
        googleSignal = null
        super.onDestroy()
    }

    /* ---------------- Form ---------------- */

    private fun setupForm() {
        modeControl.setSegments(
            listOf(
                getString(R.string.lumio_account_tab_login),
                getString(R.string.lumio_account_tab_register),
            ),
        )
        modeControl.setSelectedIndex(if (registerMode) 1 else 0)
        modeControl.setOnSegmentSelectedListener { i ->
            registerMode = i == 1
            applyMode()
            clearError()
        }

        usernameField.background = LumioAccountUi.field(this, false)
        passwordField.background = LumioAccountUi.field(this, false)
        usernameInput.setOnFocusChangeListener { _, focused ->
            usernameField.background = LumioAccountUi.field(this, focused)
        }
        passwordInput.setOnFocusChangeListener { _, focused ->
            passwordField.background = LumioAccountUi.field(this, focused)
        }
        usernameField.setOnClickListener { focus(usernameInput) }
        passwordField.setOnClickListener { focus(passwordInput) }

        // Keep Inter for the dots too (a password input type would switch to monospace)
        passwordInput.typeface = interFont(R.font.inter_medium)
        passwordInput.transformationMethod = PasswordTransformationMethod.getInstance()
        passwordInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE || actionId == EditorInfo.IME_ACTION_GO) {
                submit()
                true
            } else {
                false
            }
        }

        val clearOnEdit = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                if (errorText.isVisible) clearError()
            }
        }
        usernameInput.addTextChangedListener(clearOnEdit)
        passwordInput.addTextChangedListener(clearOnEdit)

        eye.pressSpring(0.85f)
        eye.setOnClickListener { togglePassword() }

        applyMode()
    }

    private fun applyMode() {
        primaryLabel.setText(
            if (registerMode) R.string.lumio_account_register_button else R.string.lumio_account_login_button,
        )
        rulesText.isVisible = registerMode
    }

    private fun togglePassword() {
        passwordVisible = !passwordVisible
        val selection = passwordInput.selectionEnd
        passwordInput.transformationMethod = if (passwordVisible) {
            HideReturnsTransformationMethod.getInstance()
        } else {
            PasswordTransformationMethod.getInstance()
        }
        if (selection >= 0) passwordInput.setSelection(selection.coerceAtMost(passwordInput.length()))
        eyeIcon.setImageResource(if (passwordVisible) R.drawable.lumio_ic_eye_off else R.drawable.lumio_ic_eye)
        eye.contentDescription = getString(
            if (passwordVisible) R.string.lumio_cd_hide_password else R.string.lumio_cd_show_password,
        )
    }

    private fun focus(input: EditText) {
        input.requestFocus()
        input.setSelection(input.length())
        getSystemService(InputMethodManager::class.java)?.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT)
    }

    private fun hideKeyboard() {
        val token = (currentFocus ?: window.decorView).windowToken
        getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(token, 0)
        currentFocus?.clearFocus()
    }

    /* ---------------- Actions ---------------- */

    private fun submit() {
        if (busyButton != null) return
        val username = usernameInput.text?.toString().orEmpty()
        val password = passwordInput.text?.toString().orEmpty()

        // Same checks as the server, so the common mistakes need no round trip
        val normalized = LumioAccount.normalizeUsername(username)
        if (!LumioAccount.isValidUsername(normalized)) {
            showError(R.string.lumio_account_err_username)
            return
        }
        if (!LumioAccount.isValidPassword(password)) {
            showError(R.string.lumio_account_err_password)
            return
        }

        hideKeyboard()
        clearError()
        setBusy(primary)
        val done: (Result<LumioAccount.Profile>) -> Unit = { result -> onAuthResult(result) }
        if (registerMode) {
            LumioAccount.register(this, normalized, password, done)
        } else {
            LumioAccount.login(this, normalized, password, done)
        }
    }

    private fun startGoogle() {
        if (busyButton != null) return
        hideKeyboard()
        clearError()
        setBusy(google)
        googleSignal = LumioGoogleSignIn.request(this) { outcome ->
            googleSignal = null
            if (isFinishing || isDestroyed) return@request
            when (outcome) {
                is LumioGoogleSignIn.Outcome.Token ->
                    LumioAccount.loginWithGoogleIdToken(this, outcome.idToken, outcome.displayName) { result ->
                        onAuthResult(result)
                    }
                is LumioGoogleSignIn.Outcome.Cancelled -> setBusy(null)
                is LumioGoogleSignIn.Outcome.Failed -> {
                    setBusy(null)
                    showError(outcome.message)
                }
            }
        }
    }

    private fun onAuthResult(result: Result<LumioAccount.Profile>) {
        if (isFinishing || isDestroyed) return
        setBusy(null)
        result.onSuccess {
            passwordInput.setText("")
            render()
        }.onFailure { e ->
            showError(messageFor(e))
        }
    }

    private fun confirmSignOut() {
        if (busyButton != null) return
        LumioConfirmDialog.show(
            activity = this,
            title = R.string.lumio_account_sign_out_title,
            message = R.string.lumio_account_sign_out_message,
            confirm = R.string.lumio_account_sign_out,
            cancel = R.string.lumio_account_cancel,
            danger = true,
        ) {
            setBusy(signOut)
            LumioAccount.logout(this) {
                if (isFinishing || isDestroyed) return@logout
                setBusy(null)
                render()
            }
        }
    }

    /* ---------------- State ---------------- */

    private fun render() {
        val profile = LumioAccount.profile(this)
        val signedIn = profile != null
        signedOutBox.isVisible = !signedIn
        signedInBox.isVisible = signedIn
        if (profile != null) {
            nameText.text = profile.username.ifBlank { getString(R.string.lumio_account_no_name) }
            avatarLetter.text = LumioAccountUi.initial(this, profile.username) ?: "O"
            googleChip.isVisible = profile.google
        }
        val previous = shownSignedIn
        shownSignedIn = signedIn
        if (previous != null && previous != signedIn) {
            LumioAccountUi.reveal(if (signedIn) signedInBox else signedOutBox)
        }
    }

    private fun setBusy(button: View?) {
        busyButton = button
        val busy = button != null

        primarySpinner.isVisible = button === primary
        primaryLabel.alpha = if (button === primary) 0f else 1f
        googleSpinner.isVisible = button === google
        googleContent.alpha = if (button === google) 0f else 1f
        signOutSpinner.isVisible = button === signOut
        signOutContent.alpha = if (button === signOut) 0f else 1f

        for (v in listOf(primary, google, signOut, modeControl, usernameInput, passwordInput, eye)) {
            v.isEnabled = !busy
        }
        for (v in listOf(primary, google)) {
            v.alpha = if (busy && v !== button) 0.55f else 1f
        }
    }

    private fun showError(@StringRes message: Int) {
        errorText.setText(message)
        if (!errorText.isVisible) {
            errorText.isVisible = true
            errorText.alpha = 0f
            errorText.animate().alpha(1f).setDuration(220L).start()
        }
    }

    private fun clearError() {
        errorText.animate().cancel()
        errorText.isVisible = false
    }

    @StringRes
    private fun messageFor(e: Throwable): Int =
        when ((e as? LumioAccount.AccountException)?.kind) {
            ErrorKind.BAD_USERNAME -> R.string.lumio_account_err_username
            ErrorKind.BAD_PASSWORD -> R.string.lumio_account_err_password
            ErrorKind.USERNAME_TAKEN -> R.string.lumio_account_err_taken
            ErrorKind.RATE_LIMITED -> R.string.lumio_account_err_rate_limited
            ErrorKind.TOO_MANY_REQUESTS -> R.string.lumio_account_err_too_many
            ErrorKind.INVALID_CREDENTIALS -> R.string.lumio_account_err_credentials
            ErrorKind.NETWORK -> R.string.lumio_account_err_network
            ErrorKind.SIGNED_OUT -> R.string.lumio_account_err_session
            ErrorKind.UNKNOWN, null -> R.string.lumio_account_err_unknown
        }
}
