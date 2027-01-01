package br.com.edson.wifilimit.router;

import android.content.Context;
import android.content.SharedPreferences;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.util.UUID;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class LoginVaultTest {
    @Test public void explicitReuseStaysOnSameNetwork() throws Exception {
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        LoginVault vault=new LoginVault(context);
        // Use unique synthetic network identities; no real credential is read.
        String a="fixture-network-"+UUID.randomUUID(), b="fixture-network-"+UUID.randomUUID();
        JSONObject sample=new JSONObject().put("usuario","fixture-user").put("senha","fixture-password");
        SharedPreferences prefs=context.getSharedPreferences("wifi_limit_router_login_v1",Context.MODE_PRIVATE);
        try {
            assertTrue(vault.save(a,sample));
            assertTrue(vault.hasSavedLogin(a));
            assertFalse(vault.hasSavedLogin(b));
            assertNull(vault.load(b));
            assertNull(vault.load(null));
            assertEquals("fixture-user",vault.load(a).getString("usuario"));
            String encrypted=prefs.getString(a,"");
            assertFalse(encrypted.contains("fixture-password"));
            assertFalse(encrypted.contains("fixture-user"));
            vault.suspendAutomaticLogin(a);
            assertNull(vault.loadForAutomaticLogin(a));
            // Explicit Entrar uses load on the current network, not automatic login.
            assertEquals("fixture-password",vault.load(a).getString("senha"));
            assertFalse(vault.hasSavedLogin(b));
        } finally {
            prefs.edit().remove(a).remove(b).remove("paused_"+a).remove("paused_"+b).commit();
        }
    }
}
