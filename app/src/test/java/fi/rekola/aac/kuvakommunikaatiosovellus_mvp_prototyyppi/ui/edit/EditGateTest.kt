package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.edit

import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.AppSettings
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.EditProtectionType
import org.junit.Assert.assertEquals
import org.junit.Test

class EditGateTest {
    private val challenge = MathChallenge(6, 7)
    private val settings = AppSettings(editProtectionType = EditProtectionType.MATH)

    @Test fun `correct number unlocks during editing only once without explicit submission`() {
        val gate = EditGate(settings, challenge)

        assertEquals(EditGateResult.Pending, gate.onInputChanged("4"))
        assertEquals(EditGateResult.Unlock, gate.onInputChanged("42"))
        assertEquals(EditGateResult.Pending, gate.onInputChanged("42"))
        assertEquals(EditGateResult.Pending, gate.onSubmit("42"))
    }

    @Test fun `wrong math input reports an error only when submitted`() {
        val gate = EditGate(settings, challenge)

        assertEquals(EditGateResult.Pending, gate.onInputChanged("4"))
        assertEquals(EditGateResult.Incorrect, gate.onSubmit("4"))
        assertEquals(EditGateResult.Pending, gate.onInputChanged("4a2"))
        assertEquals(EditGateResult.Incorrect, gate.onSubmit("4a2"))
        assertEquals(EditGateResult.Unlock, gate.onInputChanged(" 42 "))
    }

    @Test fun `PIN still requires explicit submission and can only unlock once`() {
        val gate = EditGate(settings.copy(editProtectionType = EditProtectionType.PIN, editPinCode = "0427"), challenge)

        assertEquals(EditGateResult.Pending, gate.onInputChanged("0427"))
        assertEquals(EditGateResult.Incorrect, gate.onSubmit("427"))
        assertEquals(EditGateResult.Unlock, gate.onSubmit("0427"))
        assertEquals(EditGateResult.Pending, gate.onSubmit("0427"))
    }
}
