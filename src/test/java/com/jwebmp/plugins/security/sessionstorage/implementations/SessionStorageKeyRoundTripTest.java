package com.jwebmp.plugins.security.sessionstorage.implementations;

import com.google.inject.Key;
import com.google.inject.name.Names;
import com.guicedee.client.IGuiceContext;
import com.guicedee.client.scopes.CallScopeProperties;
import com.guicedee.client.services.websocket.WebSocketMessageReceiver;
import com.guicedee.modules.services.jsonrepresentation.IJsonRepresentation;
import com.jwebmp.core.base.ajax.AjaxCall;
import org.junit.jupiter.api.Test;
import tools.jackson.core.type.TypeReference;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static com.jwebmp.interception.services.StaticStrings.SESSION_STORAGE_PARAMETER_KEY;
import static com.jwebmp.interception.services.StaticStrings.SESSION_STORAGE_TAB_KEY;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Pins the session key contract between the server and the browser client.
 * <p>
 * The client does no renaming: whatever entries the server pushes under {@code sessionStorage} are written to
 * {@code window.sessionStorage} one by one, and the whole {@code window.sessionStorage} is sent back with every
 * message. The server pushes the key as {@code sessionkey}, so it comes back as {@code sessionkey} and that is the
 * name the receiver has to read. These tests play the browser's part with the real WebSocket message
 * deserialisation the angular binder uses.
 */
class SessionStorageKeyRoundTripTest {
    private static final String MESSAGE_NAME = "SessionStorage";

    /** A message exactly as the browser serialises it: JSON text parsed the way the STOMP/bus binder parses it. */
    private static WebSocketMessageReceiver<?> browserMessage(String sessionStorageJson) throws Exception {
        String json = "{\"action\":\"" + MESSAGE_NAME + "\",\"data\":{\"guid\":\"" + UUID.randomUUID()
                + "\",\"sessionStorage\":" + sessionStorageJson + ",\"eventType\":\"sessionStorage\"}}";
        return IJsonRepresentation.getObjectMapper().readerFor(WebSocketMessageReceiver.class).readValue(json);
    }

    private static void receive(WebSocketMessageReceiver<?> message) {
        new SessionStorageWSMessageReceiver().receiveMessage(message).await().indefinitely();
    }

    /** What the browser stores after the server's push: every pushed entry is set in window.sessionStorage. */
    private static Map<String, String> browserStorageAfter(String pushedBody) throws Exception {
        Map<String, Object> pushed = IJsonRepresentation.getObjectMapper()
                .readValue(pushedBody, new TypeReference<Map<String, Object>>() {});
        @SuppressWarnings("unchecked")
        Map<String, String> storage = (Map<String, String>) pushed.get("sessionStorage");
        return new HashMap<>(storage);
    }

    private static String toJson(Map<String, String> storage) throws Exception {
        return IJsonRepresentation.getObjectMapper().writeValueAsString(storage);
    }

    @Test
    void theNameTheServerPushesIsTheNameTheBrowserSendsBack() throws Exception {
        CallScopeFixture.inCallScope(() -> {
            receive(browserMessage("{}"));
            Object issued = IGuiceContext.get(CallScopeProperties.class).getProperties().get(SESSION_STORAGE_TAB_KEY);
            assertNotNull(issued);
            Map<String, String> browser = browserStorageAfter(CallScopeFixture.published().getFirst().body());

            assertEquals(Map.of(SESSION_STORAGE_TAB_KEY, issued.toString()), browser);
        });
    }

    @Test
    void aKeyTheServerIssuedIsRecognisedWhenTheBrowserSendsItBack() throws Exception {
        CallScopeFixture.inCallScope(() -> {
            receive(browserMessage("{}"));
            Map<String, String> browser = browserStorageAfter(CallScopeFixture.published().getFirst().body());
            CallScopeFixture.published().clear();
            IGuiceContext.get(CallScopeProperties.class).getProperties().remove(SESSION_STORAGE_TAB_KEY);

            // a later message from the same tab carries the key it was given, plus unrelated entries of the app
            browser.put("wizardStep", "3");
            receive(browserMessage(toJson(browser)));

            assertTrue(CallScopeFixture.published().isEmpty(), "the tab already has a key, none must be issued again");
            assertNull(IGuiceContext.get(CallScopeProperties.class).getProperties().get(SESSION_STORAGE_TAB_KEY));
        });
    }

    @Test
    void aKeyInTheBrowserStorageIsNotReplacedByAFreshOneOnEveryMessage() throws Exception {
        CallScopeFixture.inCallScope(() -> {
            String known = UUID.randomUUID().toString();
            for (int i = 0; i < 3; i++) {
                receive(browserMessage("{\"" + SESSION_STORAGE_TAB_KEY + "\":\"" + known + "\"}"));
            }

            assertTrue(CallScopeFixture.published().isEmpty());
        });
    }

    @Test
    void theLegacySessionIdNameIsStillAccepted() throws Exception {
        CallScopeFixture.inCallScope(() -> {
            receive(browserMessage("{\"" + SESSION_STORAGE_PARAMETER_KEY + "\":\"" + UUID.randomUUID() + "\"}"));

            assertTrue(CallScopeFixture.published().isEmpty());
        });
    }

    @Test
    void theBrowserKeyWinsOverTheLegacyName() throws Exception {
        CallScopeFixture.inCallScope(() -> {
            receive(browserMessage("{\"" + SESSION_STORAGE_TAB_KEY + "\":\"" + UUID.randomUUID() + "\",\""
                    + SESSION_STORAGE_PARAMETER_KEY + "\":null}"));

            assertTrue(CallScopeFixture.published().isEmpty());
        });
    }

    @Test
    void aBrowserWithoutAnyKeyIsIssuedOneUnderTheTabKeyName() throws Exception {
        CallScopeFixture.inCallScope(() -> {
            receive(browserMessage("{\"unrelated\":\"x\"}"));

            assertEquals(1, CallScopeFixture.published().size());
            assertTrue(CallScopeFixture.published().getFirst().body().contains("\"" + SESSION_STORAGE_TAB_KEY + "\""));
        });
    }

    @Test
    void theInjectedStringAndUuidComeFromTheKeyTheBrowserSendsBack() throws Exception {
        CallScopeFixture.inCallScope(() -> {
            UUID tab = UUID.randomUUID();
            // the call's session storage is what the browser sent: the entries of window.sessionStorage
            IGuiceContext.get(AjaxCall.class).getSessionStorage().put(SESSION_STORAGE_TAB_KEY, tab.toString());

            assertEquals(tab.toString(), IGuiceContext.get(Key.get(String.class, Names.named("sessionstorage"))));
            assertEquals(tab, IGuiceContext.get(Key.get(UUID.class, Names.named("sessionstorage"))));
        });
    }

    @Test
    void theBrowserKeyWinsOverTheLegacyNameWhenInjecting() throws Exception {
        CallScopeFixture.inCallScope(() -> {
            UUID tab = UUID.randomUUID();
            AjaxCall<?> call = IGuiceContext.get(AjaxCall.class);
            call.getSessionStorage().put(SESSION_STORAGE_PARAMETER_KEY, UUID.randomUUID().toString());
            call.getSessionStorage().put(SESSION_STORAGE_TAB_KEY, tab.toString());

            assertEquals(tab.toString(), IGuiceContext.get(Key.get(String.class, Names.named("sessionstorage"))));
        });
    }
}
