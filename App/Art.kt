// SPDX-License-Identifier: GPL-3.0-or-later

package maru

import AwAUI.Svg.SvgDocument
import AwAUI.UI.Svg as NativeSvg
import awaui.kotlin.*

// The same little dumpling, headphones and hairpin are used for the application
// icon and for the import area. Coordinates in the portrait are 160 × 156.
private const val maru = """
<g stroke="#302b3d" stroke-width="4.4" stroke-linecap="round" stroke-linejoin="round">
  <path d="M55 40C36 23 51 6 69 10C79 -1 107 6 105 20C122 23 116 45 99 48Z" fill="#403848"/>
  <path d="M61 28Q62 19 71 18M83 14Q92 14 94 21" fill="none" stroke="#776880" stroke-width="4.5"/>
  <path d="M49 46L121 15" fill="none"/><circle cx="120" cy="15" r="6.5" fill="#ffb748" stroke-width="3"/>
  <path d="M53 43Q78 30 105 43L104 53L55 50Z" fill="#fc5865"/>
  <path d="M18 101C18 60 45 39 80 39C118 39 142 65 142 101L130 108H28Z" fill="#fc5963"/>
  <path d="M19 107C18 81 43 50 80 50C116 50 139 78 141 107C146 141 115 149 80 149C43 149 14 140 19 107Z" fill="#fffaf1"/>
  <path d="M23 114Q26 142 80 142Q131 142 137 116Q137 146 80 146Q22 146 23 114" stroke="none" fill="#ffddcc"/>
  <path d="M30 82C40 58 56 50 82 50Q109 50 126 70Q104 74 91 60Q90 72 71 77L73 65Q54 84 30 82Z" fill="#403848" stroke-width="3.2"/>
  <path d="M40 70L52 64M49 74L59 68" stroke="#ff827b" stroke-width="4"/>
  <rect x="8" y="88" width="24" height="37" rx="10" fill="#fa5967"/>
  <rect x="128" y="88" width="24" height="37" rx="10" fill="#fa5967"/>
  <path d="M16 97V111M136 97V111" stroke="#ffb5aa" stroke-width="4"/>
  <ellipse cx="47" cy="117" rx="11" ry="5.7" stroke="none" fill="#ffb5b2"/>
  <ellipse cx="113" cy="117" rx="11" ry="5.7" stroke="none" fill="#ffb5b2"/>
  <path d="M45 105L52 94L59 105M101 105L108 94L115 105M69 107Q71 118 80 109Q88 118 91 107" fill="none" stroke-width="4.6"/>
</g>"""
private const val stage = """
<svg xmlns="http://www.w3.org/2000/svg" width="320" height="208" viewBox="0 0 320 208">
  <ellipse cx="158" cy="188" rx="113" ry="9" fill="#f7dfdf"/>
  <path d="M65 146Q10 86 78 65Q115 58 164 69Q223 82 263 104Q311 133 257 160Q154 196 65 146" fill="#ffe9e6"/>
  <g fill="none" stroke="#ebaaa9" stroke-width="2.4" stroke-linecap="round">
    <path d="M68 139Q20 127 41 97Q58 74 74 100C88 122 32 152 18 122"/>
    <path d="M235 66Q254 28 273 58Q283 75 266 81Q241 84 295 105"/>
  </g>
  <g stroke="#48384b" stroke-width="3" stroke-linejoin="round">
    <path fill="#ffc85d" d="M55 26Q57 42 70 43Q57 45 55 59Q53 45 40 43Q53 41 55 26Z"/>
    <path fill="#ffc85d" d="M290 116Q291 130 304 132Q290 134 290 146Q288 134 276 132Q289 130 290 116Z"/>
    <path fill="#ff8b84" d="M236 17L238 25L246 28L238 31L236 39L233 31L225 28L233 25Z"/>
  </g>
  <circle cx="83" cy="50" r="4" fill="#fd8e92"/>
  <circle cx="24" cy="76" r="3.8" fill="#ffb245"/>
  <circle cx="278" cy="164" r="4" fill="#ff888c"/>
  <g transform="translate(211 84) rotate(12 28 45)">
    <rect x="0" y="0" width="58" height="87" rx="6" fill="#7b8cda" stroke="#373249" stroke-width="3.6"/>
    <rect x="9" y="10" width="40" height="29" rx="2" fill="#dae4ff"/>
    <rect x="9" y="48" width="40" height="29" rx="2" fill="#dae4ff"/>
    <path d="M52 9V15M52 23V29M52 37V43M52 51V57M52 65V71M52 79V81" stroke="white" stroke-width="3.8"/>
  </g>
  <g transform="translate(80 6)">""" + maru + """</g>
  <g stroke="#302b3d" stroke-width="3.7" stroke-linejoin="round" stroke-linecap="round">
    <g transform="rotate(-14 83 151)">
      <rect x="49" y="123" width="56" height="52" rx="7" fill="#ffcc65"/>
      <path d="M55 134H98M56 142H95M56 150H84" stroke="#e08c32"/>
      <path d="M64 107L72 117M75 102L78 113" stroke-width="3"/>
    </g>
    <path d="M97 160C111 122 211 122 225 160L219 180H104Z" fill="#ff6872"/>
    <rect x="101" y="132" width="117" height="55" rx="7" fill="#ff696d"/>
    <path d="M102 147H217V134H102Z" fill="#3f374e"/>
    <path d="M110 145L118 136H130L122 145ZM138 145L146 136H158L150 145ZM166 145L174 136H186L178 145ZM194 145L202 136H214L206 145Z" fill="#fff8ee" stroke="none"/>
    <path d="M154 157Q154 155 157 156L171 164Q174 166 171 168L157 176Q154 177 154 175Z" fill="#fffaf5" stroke="none"/>
    <path d="M98 140Q106 136 117 141C128 147 119 162 109 159L98 155C88 152 89 143 98 140ZM221 140Q212 137 202 141C191 147 200 162 210 159L221 155C231 152 230 143 221 140Z" fill="#fff8ed"/>
  </g>
</svg>
"""
private val badge by lazy { SvgDocument.Parse("""<svg xmlns="http://www.w3.org/2000/svg" width="160" height="156" viewBox="0 0 160 156">""" + maru + "</svg>") }
private val illustration by lazy { SvgDocument.Parse(stage) }
fun UiScope.brand(px: Int) = node(NativeSvg(badge)).size(px)
fun UiScope.mascot(compact: Boolean = false) = node(NativeSvg(illustration))
    .width(if (compact) 190 else 232).height(if (compact) 124 else 151)
