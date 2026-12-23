// SPDX-License-Identifier: GPL-3.0-or-later

package maru

import AwAUI.UI.Node
import awaui.kotlin.*
import awaui.kotlin.icons.*

val ink = Color("#252635")
val bodyColor = Color("#4c4e62")
val muted = Color("#838699")
val edge = Color("#e6e7ee")
val accent = Color("#ee5266")
val accentInk = Color("#e33f55")
val pale = Color("#fff0f1")
val green = Color("#19a67a")
val warning = Color("#cb394d")
val paper = Color("#f5f6fa")

const val css = """
* { font-family:"PingFang SC","Hiragino Sans GB","Microsoft YaHei","Noto Sans CJK SC","DejaVu Sans",sans-serif; }
button {
    height:36px; padding:0 13px; border:1px solid #e1e3eb; border-radius:9px; background-color:white;
    color:#484b60; font-size:14px; display:flex; align-items:center; justify-content:center;
    cursor:pointer; flex-shrink:0;
}
button:hover { background-color:#f4f5fa; border-color:#c8ccda; }
button:active { background-color:#e9ebf1; }
button:focus-visible { outline:2px solid #ffb2b9; }
button:disabled { color:#acafbc; border-color:#ebeaf0; cursor:default; background-color:#f7f7fa; }
.primary { color:white; background-color:#f25367; border:none; font-weight:600; }
.primary:hover { background-color:#e34159; }
.primary:active { background-color:#d93450; }
.primary:disabled { background-color:#f6a5b0; color:#fff; }
.soft { color:#e3445a; background-color:#fff0f1; border:none; }
.soft:hover { background-color:#ffdee2; }
.bare { background-color:transparent; border:none; padding:0 8px; color:#777b8f; font-size:13px; }
.bare:hover { background-color:#f3f4f8; color:#2e2f40; }
.flat { background-color:transparent; border:none; padding:0 12px; color:#626579; }
.flat:hover { color:#262739; background-color:#f7f7fb; }
.tab { background-color:transparent; border:none; padding:0 12px; font-size:15px; color:#606476; border-radius:10px; }
.tab:hover { color:#ed5063; background-color:#fff6f6; }
.current { background-color:#fff0f1; color:#e5455c; font-weight:600; }
.current:hover { background-color:#ffe5e9; }
.pick { padding:0 3px; border:none; color:#666a7f; background-color:transparent; border-radius:7px; font-size:13px; }
.pick:hover { color:#202234; background-color:#e9ebf1; }
.chosen { background-color:#fff; color:#2c2c3c; font-weight:600; border:1px solid #e2e4eb; box-shadow:0 1px 2px #3834570f; }
.chosen:hover { color:#e44259; background-color:white; }
.preset { padding:0 3px; font-size:14px; background-color:white; border-color:#e3e5ee; border-radius:10px; }
.preset:hover { background-color:#fff7f7; border-color:#ffc3cb; }
.marked { color:#e7475d; background-color:#fff3f4; border:1.5px solid #f7687b; font-weight:600; }
.marked:hover { border-color:#f25367; background-color:#ffeaec; }
.file { background-color:#fff; border:1px solid #eaebf0; border-radius:11px; cursor:pointer; }
.file:hover { background-color:#fafafe; border-color:#d9dce7; }
.focused { background-color:#fff7f7; border-color:#ffaab5; }
.focused:hover { background-color:#fff4f5; border-color:#fd8998; }
.drop { background-color:#fdfafb; border:1px dashed #f3cbd1; border-radius:13px; }
.area { min-width:0; min-height:0; }
input { height:36px; padding:0 11px; font-size:14px; color:#252635; background-color:white; border:1px solid #dedfe8; border-radius:8px; }
input:focus { border-color:#f36275; }
"""
fun <N : Node> N.card(): N = background(Color.white).cornerRadius(16).border(edge)
    .css("min-height:0;min-width:0;box-shadow:0 2px 5px #35365504")
fun <N : Node> N.fixed(): N = css("flex-shrink:0")
fun <N : Node> N.center(): N = css("align-items:center;justify-content:center")
fun <N : Node> N.oneLine(): N = css("white-space:nowrap;overflow:hidden;text-overflow:ellipsis;min-width:0")
fun String.shorten(n: Int): String = if (length <= n) this else take(n / 2) + "…" + takeLast(n / 2 - 1)

fun UiScope.glyph(name: String, px: Int = 18) = Icon(name).size(px)
fun UiScope.rule() = VStack {}.height(1).fillWidth().background(edge).fixed()
fun UiScope.bar() = VStack {}.width(1).height(20).background(edge).fixed()
fun UiScope.action(icon: String, text: String, style: String = "bare", size: Int = 16, perform: () -> Unit) =
    Button(action = perform) {
        HStack(7) { glyph(icon, size); Text(text) }.center()
    }.classes(style).accessibilityLabel(text)

fun UiScope.symbol(icon: String, title: String, action: () -> Unit) =
    Button(action = action) { glyph(icon, 17) }.classes("bare").size(32)
        .accessibilityLabel(title).tooltip(title)

fun UiScope.title(icon: String, text: String) {
    glyph(icon, 19).foregroundColor(bodyColor)
    Text(text).fontSize(17).bold().foregroundColor(ink)
}

fun UiScope.note(text: String) = Text(text).fontSize(13).foregroundColor(muted).css("line-height:21px")
fun UiScope.caption(text: String) = Text(text).fontSize(14).foregroundColor(bodyColor)
fun UiScope.countBadge(n: Int) =
    Text(n.toString()).padding(horizontal=8, vertical=2).fontSize(12).bold().cornerRadius(10)
        .background(if (n == 0) paper else pale).foregroundColor(if (n == 0) muted else accentInk)
