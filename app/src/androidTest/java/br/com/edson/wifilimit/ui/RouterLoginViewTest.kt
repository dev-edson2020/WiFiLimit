package br.com.edson.wifilimit.ui

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import br.com.edson.wifilimit.BuildConfig
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Uses the production native form with fictitious inputs only, without accessing a router. */
@RunWith(AndroidJUnit4::class)
class RouterLoginViewTest {
    @Test fun nativeLoginHasOneEntryActionAndNoVendorBranding() {
        assumeTrue(BuildConfig.FAMILY_STAGING)
        val target=InstrumentationRegistry.getInstrumentation().targetContext
        val launcher=requireNotNull(target.packageManager.getLaunchIntentForPackage(target.packageName))
        val type=Class.forName("br.com.edson.wifilimit.router.RouterLoginView")
        val ctor=type.getDeclaredConstructor(android.content.Context::class.java,Boolean::class.javaPrimitiveType!!).apply { isAccessible=true }
        ActivityScenario.launch<Activity>(launcher).use { scenario ->
            for(dark in listOf(true,false)) {
                scenario.onActivity { activity ->
                    val view=ctor.newInstance(activity,dark) as ViewGroup
                    fun all(v:View):List<View> = listOf(v) +
                        if(v is ViewGroup) (0 until v.childCount).flatMap { all(v.getChildAt(it)) } else emptyList()
                    val nodes=all(view)
                    fun field(name:String)=type.getDeclaredField(name).apply {isAccessible=true}.get(view)
                    val enter=field("enter") as Button
                    val forget=field("forget") as Button
                    val user=field("user") as EditText
                    val password=field("password") as EditText
                    assertEquals(listOf("Entrar"),nodes.filterIsInstance<Button>().filter {it.visibility==View.VISIBLE}.map{it.text.toString()})
                    assertEquals(View.GONE,forget.visibility)
                    assertEquals("Usuário",user.contentDescription)
                    assertEquals("Senha",password.contentDescription)
                    assertTrue(password.transformationMethod is android.text.method.PasswordTransformationMethod)
                    assertFalse(user.isSaveEnabled)
                    assertFalse(password.isSaveEnabled)
                    val privateInput=type.getDeclaredMethod("hasPrivateInput").apply {isAccessible=true}
                    val captureLock=type.getDeclaredMethod("setCaptureLock",Runnable::class.java).apply {isAccessible=true}
                    var locks=0
                    captureLock.invoke(view,Runnable {locks++})
                    assertEquals(false,privateInput.invoke(view))
                    user.setText("fixture")
                    assertTrue(locks>0)
                    assertEquals(true,privateInput.invoke(view))
                    user.setText("")
                    assertEquals(false,privateInput.invoke(view))
                    assertTrue(nodes.filterIsInstance<TextView>().none { it.text.toString() in listOf("ZTE","English","Português","Voltar","Entrar e lembrar senha") })
                    val density=activity.resources.displayMetrics.density
                    val width=(360*density).toInt()
                    val height=(650*density).toInt()
                    view.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(height,View.MeasureSpec.EXACTLY))
                    view.layout(0,0,width,height)
                    assertEquals(user.width,password.width)
                    assertEquals(user.width,enter.width)
                    assertTrue(enter.height >= (48*density).toInt())
                    val bmp=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888)
                    view.draw(Canvas(bmp))
                    val png=if(dark)"router-login-dark.png" else "router-login-light.png"
                    File(target.filesDir,png).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG,100,it) }
                    bmp.recycle()
                    // Export only this empty, synthetic native view. Never capture real authentication.
                    android.os.ParcelFileDescriptor.AutoCloseInputStream(
                        InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(
                            "run-as ${target.packageName} cat files/$png > /data/local/tmp/$png"
                        )
                    ).use { it.readBytes() }
                    val original=enter.text.toString()
                    val setBusy=type.getDeclaredMethod("setBusy",Boolean::class.javaPrimitiveType!!).apply {isAccessible=true}
                    setBusy.invoke(view,true)
                    assertEquals("Entrando…",enter.text.toString())
                    assertFalse(enter.isEnabled)
                    setBusy.invoke(view,false)
                    assertEquals(original,enter.text.toString())
                    assertTrue(enter.isEnabled)
                }
            }
        }
    }
}
