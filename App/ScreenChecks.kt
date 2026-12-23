// SPDX-License-Identifier: GPL-3.0-or-later

package maru

import AwAUI.Headless.HeadlessStorageFile
import AwAUI.Headless.HeadlessStorageFolder
import AwAUI.Headless.HeadlessWindow
import AwAUI.Platform.*
import AwAUI.Size
import AwAUI.UI.Element
import System.TimeSpan
import System.Collections.Generic.List as ClrList
import awaui.kotlin.hosting.*
import kotlin.clr.byref

private fun find(node: Element, id: String): Element? {
    if (node.Id == id) return node
    var child = node.FirstChild
    while (child != null) {
        val result = find(child, id)
        if (result != null) return result
        child = child.NextSibling
    }
    return null
}

fun testScreens(args: Array<String>) {
    val s = Studio(true)
    try {
        headless(Home(s), Size(windowWidth.toFloat(), windowHeight.toFloat()), css, { s.attach(it) }) { host, platform ->
            val window = host.Window as HeadlessWindow
            fun element(id: String): Element =
                find(host.Root.RootElement, id) ?: error("Missing #$id")
            fun snap(name: String) {
                platform.RunFrame()
                platform.RunFrame()
                saveFrame(host, "$name.png")
            }
            fun press(id: String) {
                platform.RunFrame()
                val target = element(id)
                val point = target.BoundingRect.Center
                println("Click $id at ${point.X}, ${point.Y}")
                var down = RawPointerEvent(RawPointerEventType.Down, PointerType.Mouse, 1L, point,
                    PointerButtons.Left, PointerButtons.Left, KeyModifiers.None, TimeSpan.Zero)
                var up = RawPointerEvent(RawPointerEventType.Up, PointerType.Mouse, 1L, point,
                    PointerButtons.Left, PointerButtons.None, KeyModifiers.None, TimeSpan.Zero)
                window.SendPointer(byref(down))
                window.SendPointer(byref(up))
                platform.RunFrame()
            }
            platform.pump { s.version.isNotEmpty() || s.message.isNotEmpty() }
            snap("home")
            window.SetClientSize(Size(1040f, 700f))
            snap("smaller")
            window.SetClientSize(Size(windowWidth.toFloat(), windowHeight.toFloat()))
            press("preset-2")
            check(s.options.codec == "H.265" && s.options.height == 720)
            press("less")
            check(s.options.crf == 26)
            press("crf")
            check(s.options.crf == 25 || s.options.crf == 26)
            press("rate-mode")
            check(s.options.rateMode)
            press("reset")
            check(s.options.crf == 22 && !s.options.rateMode)
            press("settings")
            check(s.panel == "settings")
            snap("settings")
            press("back")
            press("queue")
            check(s.panel == "queue")
            snap("empty-queue")
            press("back")
            if (args.size > 2) {
                platform.HeadlessStorageProvider.EnqueueOpenFolder(HeadlessStorageFolder.FromTempPath(args[2]))
                press("output")
                platform.pump { s.output.isNotEmpty() }
                val files = ClrList<StorageFile>()
                files.Add(HeadlessStorageFile.FromTempPath(args[1]))
                val drop = DataTransfer()
                drop.Files = files
                val point = element("drop-zone").BoundingRect.Center
                window.SendDragEnter(drop, point, DragDropEffects.Copy, KeyModifiers.None)
                window.SendDrop(drop, point, DragDropEffects.Copy, KeyModifiers.None)
                platform.pump { s.files.isNotEmpty() && !s.files[0].pending }
                snap("files")
                press("details")
                check(s.panel == "info")
                snap("details")
                press("back")
                press("preview")
                check(s.panel == "command")
                snap("command")
                press("copy")
                platform.pump { s.notice.isNotEmpty() }
                press("back")
                press("add-job")
                check(s.waiting == 1) { s.message }
            }
            for (mode in Mode.entries) {
                press("nav-${mode.name}")
                check(s.mode == mode)
                snap(mode.name)
            }
            if (args.size > 2) {
                press("next-track")
                check(s.options.track == 1)
                press("start")
                check(s.panel == "queue") { s.message }
                platform.pump { s.unfinished == 0 }
                snap("queue")
                check(s.queue.size == 2 && s.queue.all { it.status == "done" })
                press("job-1")
                check(s.focus === s.queue.first())
                press("cleanup")
                check(s.queue.isEmpty() && s.focus == null)
                press("back")
                press("remove-0")
                check(s.files.isEmpty() && s.selected == null)
            }
            println("PASS native headless controls, file selection, queue and interactions")
        }
    } finally { s.close() }
}
