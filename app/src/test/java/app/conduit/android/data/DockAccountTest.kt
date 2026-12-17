package app.conduit.android.data

import app.conduit.android.net.AuthMode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DockAccountTest {
    private fun creds(url: String = "https://a.example", mode: AuthMode? = AuthMode.Password("me", "pw"), biometric: Boolean = false) =
        Credentials(baseUrl = url, mode = mode, requireBiometric = biometric)

    @Test fun reauthenticatingKeepsTheAccount() {
        assertTrue(sameDockAccount(creds(), creds(mode = AuthMode.Password("me", "new"), biometric = true)))
        assertTrue(sameDockAccount(creds(mode = AuthMode.Token("a")), creds(mode = AuthMode.Token("b"))))
    }

    @Test fun switchingDashboardKeepsTheSignInId() {
        assertTrue(sameDockAccount(creds(), creds(url = "https://b.example")))
    }

    @Test fun anotherAccountResets() {
        assertFalse(sameDockAccount(null, creds()))
        assertFalse(sameDockAccount(creds(), creds(mode = AuthMode.Password("you", "pw"))))
        assertFalse(sameDockAccount(creds(), creds(mode = AuthMode.Token("t"))))
    }
}
