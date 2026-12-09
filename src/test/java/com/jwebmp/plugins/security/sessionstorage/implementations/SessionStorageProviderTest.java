package com.jwebmp.plugins.security.sessionstorage.implementations;

import com.google.inject.Key;
import com.google.inject.ProvisionException;
import com.google.inject.name.Names;
import com.guicedee.client.IGuiceContext;
import com.jwebmp.core.base.ajax.AjaxCall;
import com.jwebmp.core.base.ajax.AjaxResponse;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static com.jwebmp.interception.services.StaticStrings.SESSION_STORAGE_PARAMETER_KEY;
import static com.jwebmp.interception.services.StaticStrings.SESSION_STORAGE_TAB_KEY;
import static org.junit.jupiter.api.Assertions.*;

/** Resolves the {@code @Named("sessionstorage")} bindings the way application code injects them. */
class SessionStorageProviderTest {
    private static final Key<String> STRING_KEY = Key.get(String.class, Names.named("sessionstorage"));
    private static final Key<UUID> UUID_KEY = Key.get(UUID.class, Names.named("sessionstorage"));

    @Test
    void aCallWithoutAnySessionStorageHasNoIdentityYet() throws Exception {
        CallScopeFixture.inCallScope(() -> {
            assertNull(IGuiceContext.get(STRING_KEY));
            assertNull(IGuiceContext.get(UUID_KEY));
        });
    }

    @Test
    void theStoredKeyIsInjectedAsTheStringAndAsAParsedUuid() throws Exception {
        CallScopeFixture.inCallScope(() -> {
            UUID known = UUID.randomUUID();
            IGuiceContext.get(AjaxCall.class).getSessionStorage().put(SESSION_STORAGE_PARAMETER_KEY, known.toString());

            assertEquals(known.toString(), IGuiceContext.get(STRING_KEY));
            assertEquals(known, IGuiceContext.get(UUID_KEY));
        });
    }

    @Test
    void aCallWithOtherEntriesButNoKeyIsGivenOneThatIsEchoedBackToTheBrowser() throws Exception {
        CallScopeFixture.inCallScope(() -> {
            AjaxCall<?> call = IGuiceContext.get(AjaxCall.class);
            AjaxResponse<?> response = IGuiceContext.get(AjaxResponse.class);
            call.getSessionStorage().put("wizardStep", "3");

            String generated = IGuiceContext.get(STRING_KEY);

            assertDoesNotThrow(() -> UUID.fromString(generated));
            assertEquals(generated, call.getSessionStorage().get(SESSION_STORAGE_TAB_KEY));
            // the browser stores the name that is pushed, and sends that name back on the next call
            assertEquals(generated, response.getSessionStorage().get(SESSION_STORAGE_TAB_KEY));
            assertFalse(response.getSessionStorage().containsKey(SESSION_STORAGE_PARAMETER_KEY));
            assertEquals(UUID.fromString(generated), IGuiceContext.get(UUID_KEY), "both bindings agree on one identity");
        });
    }

    @Test
    void localStorageIsNotMistakenForSessionStorage() throws Exception {
        CallScopeFixture.inCallScope(() -> {
            IGuiceContext.get(AjaxCall.class).getLocalStorage().put(SESSION_STORAGE_PARAMETER_KEY, UUID.randomUUID().toString());

            assertNull(IGuiceContext.get(STRING_KEY), "per-tab identity must come from the session storage only");
        });
    }

    @Test
    void aTamperedKeyThatIsNotAUuidIsRejectedForTheUuidBinding() throws Exception {
        CallScopeFixture.inCallScope(() -> {
            IGuiceContext.get(AjaxCall.class).getSessionStorage().put(SESSION_STORAGE_PARAMETER_KEY, "not-a-uuid");

            ProvisionException failure = assertThrows(ProvisionException.class, () -> IGuiceContext.get(UUID_KEY));
            assertInstanceOf(IllegalArgumentException.class, failure.getCause());
        });
    }
}
