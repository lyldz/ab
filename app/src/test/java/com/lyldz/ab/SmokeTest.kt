package com.lyldz.ab

import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToString
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Gerçek MainActivity'yi açıp ekranlar arasında gezer. Amaç: derleme ve birim testlerinin
 * yakalayamadığı çalışma anı Compose çökmelerini (örn. sürüm uyumsuzluğundan LocalLifecycleOwner
 * hatası) CI'da yakalamak. Metinler İngilizce varsayılan dilden okunur.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-normal-xxhdpi") // gerçek telefon boyutu
class SmokeTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    /** Bulunamazsa ekranın anlamsal ağacını hata mesajına koyar, CI günlüğünden teşhis edilebilsin. */
    private fun waitFor(text: String) {
        try {
            compose.waitUntil(20_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        } catch (e: ComposeTimeoutException) {
            throw AssertionError("'$text' bulunamadı. Ekran:\n" + compose.onRoot().printToString(), e)
        }
    }

    private fun tap(text: String) {
        waitFor(text)
        val node = compose.onNodeWithText(text)
        runCatching { node.performScrollTo() } // kaydırılabilir bir alanda değilse atla
        node.performClick()
    }

    @Test
    fun onboardingThenAllTabsOpenWithoutCrashing() {
        // karşılama → kilo/hareket → gün düzeni → izinler → özet → ana ekran
        tap("Let's start")
        tap("Continue")
        tap("Continue")
        tap("Continue")
        tap("Start with Āb")

        waitFor("TODAY'S TIMELINE") // ana ekran açıldı
        // büyük "+" düğmesi (varsayılan bardak) kayıt ekler; erişilebilirlik açıklamasıyla bulunur
        compose.onNodeWithContentDescription("+200 ml").performScrollTo().performClick()
        waitFor("Added 200 ml")

        // sağ üst profil düğmesi: kişisel bilgiler, kilo, hedef, konum
        compose.onNodeWithContentDescription("Profile & goal").performClick()
        waitFor("Weight (kg)")
        compose.onNodeWithContentDescription("Back").performClick()
        waitFor("TODAY'S TIMELINE")

        tap("History") // ana gezinmedeki geçmiş/istatistik alanı
        waitFor("Today")
        tap("Charts") // geçmiş alanının içindeki segmentli grafikler seçimi
        waitFor("7 days")
        tap("Settings") // alt gezinme: Ayarlar
        waitFor("Goal & daily schedule")
        tap("Today")
        waitFor("TODAY'S TIMELINE")
    }
}
