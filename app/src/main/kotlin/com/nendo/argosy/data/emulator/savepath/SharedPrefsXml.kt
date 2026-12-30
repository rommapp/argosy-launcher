package com.nendo.argosy.data.emulator.savepath

import org.w3c.dom.Element
import javax.xml.parsers.DocumentBuilderFactory

internal object SharedPrefsXml {

    fun parse(xml: String): Map<String, String> {
        val root = runCatching {
            DocumentBuilderFactory.newInstance().newDocumentBuilder()
                .parse(xml.byteInputStream()).documentElement
        }.getOrNull() ?: return emptyMap()
        val nodes = root.childNodes
        return (0 until nodes.length)
            .mapNotNull { nodes.item(it) as? Element }
            .filter { it.hasAttribute("name") }
            .associate { it.getAttribute("name") to valueOf(it) }
    }

    private fun valueOf(element: Element): String =
        if (element.hasAttribute("value")) element.getAttribute("value") else element.textContent.orEmpty().trim()
}
