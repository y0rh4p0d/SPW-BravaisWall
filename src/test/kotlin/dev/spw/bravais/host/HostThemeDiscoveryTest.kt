package dev.spw.bravais.host

import dev.spw.bravais.host.HostBytecodeIndex.Body
import dev.spw.bravais.host.HostBytecodeIndex.Field
import dev.spw.bravais.host.HostBytecodeIndex.Method
import java.lang.reflect.Modifier
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class HostThemeDiscoveryTest {

    @Test
    fun `prefers public SaltTheme on SPW 1_20 and newer`() {
        val saltConfigs = Method(
            "com/moriafly/salt/ui/SaltTheme",
            "getConfigs",
            "(Landroidx/compose/runtime/Composer;I)Lcom/moriafly/salt/ui/SaltConfigs;"
        )
        val saltDark = Method(
            "com/moriafly/salt/ui/SaltConfigs",
            "isDarkTheme",
            "()Z"
        )
        val index = HostBytecodeIndex(
            listOf(
                Body(saltConfigs, Modifier.PUBLIC, emptyList(), emptyList()),
                Body(saltDark, Modifier.PUBLIC, emptyList(), emptyList())
            ),
            emptyList()
        )

        val targets = HostThemeDiscovery.discover(index, "androidx/compose/ui/CaptionEntry")
        assertTrue(targets.publicSaltTheme())
        assertEquals(saltConfigs, targets.configs())
        assertEquals(saltDark, targets.dark())
    }

    @Test
    fun `falls back to legacy obfuscated palette discovery on older SPW`() {
        val captionOwner = "androidx/compose/ui/CaptionEntry"
        val paletteGetter = Method("host/Theme", "colors", "(Landroidx/compose/runtime/Composer;)Lhost/Palette;")
        val configsGetter = Method("host/Theme", "configs", "(Landroidx/compose/runtime/Composer;)Lhost/Configs;")
        val darkGetter = Method("host/Configs", "isDark", "()Z")
        val colorCall = Method("androidx/compose/ui/graphics/Color", "unbox-impl", "()J")

        val bodies = listOf(
            Body(
                Method(captionOwner, "entry", "(Landroidx/compose/runtime/Composer;I)V"),
                Modifier.PUBLIC or Modifier.STATIC,
                listOf(paletteGetter),
                emptyList()
            ),
            Body(
                paletteGetter,
                Modifier.PUBLIC or Modifier.STATIC,
                listOf(
                    configsGetter,
                    darkGetter,
                    Method("host/Palette", "light", "()Lhost/Palette;"),
                    Method("host/Palette", "dark", "()Lhost/Palette;")
                ),
                emptyList()
            ),
            Body(
                configsGetter,
                Modifier.PUBLIC or Modifier.STATIC,
                listOf(Method("androidx/compose/runtime/Composer", "consume", "(Landroidx/compose/runtime/CompositionLocal;)Ljava/lang/Object;")),
                emptyList()
            ),
            Body(
                darkGetter,
                Modifier.PUBLIC,
                listOf(Method("java/lang/Boolean", "booleanValue", "()Z")),
                listOf(Field("host/Configs", "darkState", "Landroidx/compose/runtime/MutableState;"))
            ),
            Body(Method("host/Palette", "c1", "()J"), Modifier.PUBLIC, listOf(colorCall), emptyList()),
            Body(Method("host/Palette", "c2", "()J"), Modifier.PUBLIC, listOf(colorCall), emptyList()),
            Body(Method("host/Palette", "c3", "()J"), Modifier.PUBLIC, listOf(colorCall), emptyList())
        )

        val targets = HostThemeDiscovery.discover(HostBytecodeIndex(bodies, emptyList()), captionOwner)
        assertFalse(targets.publicSaltTheme())
        assertEquals(configsGetter, targets.configs())
        assertEquals(darkGetter, targets.dark())
    }
}
