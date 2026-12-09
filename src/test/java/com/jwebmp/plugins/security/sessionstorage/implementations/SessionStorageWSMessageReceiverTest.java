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
}
