package work.igor.telephone.voiture

import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Test
import work.igor.commun.ActionError
import work.igor.commun.ActionOutcome
import work.igor.voiture.ecrans.messages.EnvoiMessage

class MessagesAutoradioTest {
    @Test fun `what the phone answered to the reply becomes a short spoken sentence`() {
        assertEquals(EnvoiMessage.Envoye, MessagesAutoradio.issue(ActionOutcome.Ok(JsonObject(emptyMap()))))
        assertEquals(EnvoiMessage.PasDeReponse, MessagesAutoradio.issue(ActionOutcome.Err(ActionError.NoReply)))
        assertEquals(EnvoiMessage.Introuvable, MessagesAutoradio.issue(ActionOutcome.Err(ActionError.NotFound)))
        assertEquals(EnvoiMessage.HorsLigne, MessagesAutoradio.issue(ActionOutcome.Err(ActionError.Offline)))
        assertEquals(EnvoiMessage.HorsLigne, MessagesAutoradio.issue(ActionOutcome.Err(ActionError.Timeout)))
        assertEquals(EnvoiMessage.Refuse, MessagesAutoradio.issue(ActionOutcome.Err(ActionError.Refused)))
        assertEquals(EnvoiMessage.Echec, MessagesAutoradio.issue(ActionOutcome.Err(ActionError.Limit)))
        assertEquals(EnvoiMessage.Echec, MessagesAutoradio.issue(ActionOutcome.Err(ActionError.Invalid)))
    }
}
