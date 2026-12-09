package com.jwebmp.plugins.security.sessionstorage.implementations;

import com.guicedee.client.IGuiceContext;
import com.guicedee.client.scopes.CallScopeProperties;
import com.guicedee.client.services.websocket.WebSocketMessageReceiver;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static com.jwebmp.interception.services.StaticStrings.SESSION_STORAGE_PARAMETER_KEY;
import static com.jwebmp.interception.services.StaticStrings.SESSION_STORAGE_TAB_KEY;
import static org.junit.jupiter.api.Assertions.*;

class SessionStorageWSMessageReceiverTest {
    private static WebSocketMessageReceiver<?> message(Object sessionStorage) {
        Map<String, Object> data = new HashMap<>();
        if (sessionStorage != null) {
            data.put("sessionStorage", sessionStorage);
        }
        return new WebSocketMessageReceiver<>("SessionStorage", data);
    }

    private static void receive(WebSocketMessageReceiver<?> message) {
        new SessionStorageWSMessageReceiver().receiveMessage(message).await().indefinitely();
    }

    private static Object issuedTabKey() {
        return IGuiceContext.get(CallScopeProperties.class).getProperties().get(SESSION_STORAGE_TAB_KEY);
    }

    private static void assertIssuedOneNewKey() {
        Object issued = issuedTabKey();
        assertNotNull(issued, "a tab key must be recorded for the call");
        assertDoesNotThrow(() -> UUID.fromString(issued.toString()));
        assertEquals(1, CallScopeFixture.published().size());
        CallScopeFixture.Published sent = CallScopeFixture.published().getFirst();
        assertTrue(sent.address().endsWith(issued.toString()), sent.address());
        assertTrue(sent.body().contains("\"" + SESSION_STORAGE_TAB_KEY + "\" : \"" + issued + "\""), sent.body());
    }

    @Test
    void listensForTheSessionStorageMessageTheBootCodeSends() {
        assertEquals(Set.of("SessionStorage"), new SessionStorageWSMessageReceiver().messageNames());
    }

    @Test
    void aTabThatAlreadyHasAKeyIsNotIssuedAnotherOne() throws Exception {
        CallScopeFixture.inCallScope(() -> {
            receive(message(new HashMap<>(Map.of(SESSION_STORAGE_PARAMETER_KEY, UUID.randomUUID().toString()))));

            assertNull(issuedTabKey());
            assertTrue(CallScopeFixture.published().isEmpty());
        });
    }

    @Test
    void aTabThatSendsAnExplicitNullKeyIsIssuedOne() throws Exception {
        CallScopeFixture.inCallScope(() -> {
            Map<String, Object> storage = new HashMap<>();
            storage.put(SESSION_STORAGE_PARAMETER_KEY, null);

            receive(message(storage));

            assertIssuedOneNewKey();
        });
    }

    @Test
    void aTabWithEmptySessionStorageIsIssuedAKey() throws Exception {
        CallScopeFixture.inCallScope(() -> {
            receive(message(new HashMap<>()));

            assertIssuedOneNewKey();
        });
    }

    @Test
    void aMessageThatCarriesNoSessionStorageAtAllStillGetsAKey() throws Exception {
        CallScopeFixture.inCallScope(() -> {
            receive(message(null));

            assertIssuedOneNewKey();
        });
    }

    @Test
    void eachAnonymousTabGetsADifferentKey() throws Exception {
        CallScopeFixture.inCallScope(() -> {
            receive(message(new HashMap<>()));
            Object first = issuedTabKey();
            receive(message(new HashMap<>()));

            assertNotEquals(first, issuedTabKey());
            assertEquals(2, CallScopeFixture.published().size());
        });
    }

    @Test
    void aMalformedSessionStoragePayloadIsIgnoredWithoutFailingTheSocket() throws Exception {
        CallScopeFixture.inCallScope(() -> {
            assertDoesNotThrow(() -> receive(message("this is not a map")));

            assertNull(issuedTabKey());
            assertTrue(CallScopeFixture.published().isEmpty());
        });
    }

    private static final java.util.List<Object> TAMPERED_KEYS = java.util.Arrays.asList("Everyone", "../../admin", "", "   ", "not-a-uuid", "1-1-1-1-1",
            UUID.randomUUID() + "x", "{" + UUID.randomUUID() + "}", "١٢٣٤٥٦٧٨-1234-1234-1234-123456789abc",
            42, true, java.util.List.of("a"), Map.of("a", "b"), null);

    @Test
    void aKeyThatIsNotAUuidIsNeverJoinedAsABroadcastGroupAndTheTabIsIssuedAFreshOne() throws Exception {
        for (String name : new String[] {SESSION_STORAGE_TAB_KEY, SESSION_STORAGE_PARAMETER_KEY}) {
            for (Object tampered : TAMPERED_KEYS) {
                CallScopeFixture.inCallScope(() -> {
                    Map<String, Object> storage = new HashMap<>();
                    storage.put(name, tampered);

                    receive(message(storage));

                    String what = name + "=" + tampered;
                    assertIssuedOneNewKey();
                    assertNotEquals(String.valueOf(tampered), issuedTabKey().toString(), "a client supplied name must never become a broadcast group: " + what);
                });
            }
        }
    }

    @Test
    void aUpperCaseKeyIsTheSameIdentityAsTheLowerCaseOneIssued() throws Exception {
        CallScopeFixture.inCallScope(() -> {
            receive(message(new HashMap<>(Map.of(SESSION_STORAGE_TAB_KEY, UUID.randomUUID().toString().toUpperCase()))));

            assertNull(issuedTabKey());
            assertTrue(CallScopeFixture.published().isEmpty(), "a recognised key is not replaced");
        });
    }

    @Test
    void theTabKeyWinsOverTheLegacyKeyAndAnInvalidTabKeyFallsBackToIssuingOne() throws Exception {
        CallScopeFixture.inCallScope(() -> {
            Map<String, Object> storage = new HashMap<>();
            storage.put(SESSION_STORAGE_TAB_KEY, UUID.randomUUID().toString());
            storage.put(SESSION_STORAGE_PARAMETER_KEY, "Everyone");

            receive(message(storage));

            assertNull(issuedTabKey(), "the valid tab key is kept and nothing is issued");
            assertTrue(CallScopeFixture.published().isEmpty());
        });
    }

    @Test
    void messagesWithoutADataMapDoNotFailTheSocketOrIssueAKey() throws Exception {
        CallScopeFixture.inCallScope(() -> {
            WebSocketMessageReceiver<?> message = new WebSocketMessageReceiver<>("SessionStorage", null);

            assertDoesNotThrow(() -> receive(message));

            assertNull(issuedTabKey());
            assertTrue(CallScopeFixture.published().isEmpty());
        });
    }
}
