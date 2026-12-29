package com.cavylife

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.time.ZoneId

/** One version's main changes; [notes] is a string-array (EN + PT). Newest first in [RELEASES]. */
data class ReleaseNote(val name: String, val code: Int, val notes: Int)

val RELEASES = listOf(
    ReleaseNote("1.112", 150, R.array.rn_1_112),
    ReleaseNote("1.111", 149, R.array.rn_1_111),
    ReleaseNote("1.110", 148, R.array.rn_1_110),
    ReleaseNote("1.109", 147, R.array.rn_1_109),
    ReleaseNote("1.108", 146, R.array.rn_1_108),
    ReleaseNote("1.107", 145, R.array.rn_1_107),
    ReleaseNote("1.106", 144, R.array.rn_1_106),
    ReleaseNote("1.105", 143, R.array.rn_1_105),
    ReleaseNote("1.104", 142, R.array.rn_1_104),
    ReleaseNote("1.103", 141, R.array.rn_1_103),
    ReleaseNote("1.102", 140, R.array.rn_1_102),
    ReleaseNote("1.101", 139, R.array.rn_1_101),
    ReleaseNote("1.100", 138, R.array.rn_1_100),
    ReleaseNote("1.99", 137, R.array.rn_1_99),
    ReleaseNote("1.98", 136, R.array.rn_1_98),
    ReleaseNote("1.97", 135, R.array.rn_1_97),
    ReleaseNote("1.96", 134, R.array.rn_1_96),
    ReleaseNote("1.95", 133, R.array.rn_1_95),
    ReleaseNote("1.94", 132, R.array.rn_1_94),
    ReleaseNote("1.93", 131, R.array.rn_1_93),
    ReleaseNote("1.92", 130, R.array.rn_1_92),
    ReleaseNote("1.91", 129, R.array.rn_1_91),
    ReleaseNote("1.90", 128, R.array.rn_1_90),
    ReleaseNote("1.89", 127, R.array.rn_1_89),
    ReleaseNote("1.88", 126, R.array.rn_1_88),
    ReleaseNote("1.87", 125, R.array.rn_1_87),
    ReleaseNote("1.86", 124, R.array.rn_1_86),
    ReleaseNote("1.85", 123, R.array.rn_1_85),
    ReleaseNote("1.84", 122, R.array.rn_1_84),
    ReleaseNote("1.83", 121, R.array.rn_1_83),
    ReleaseNote("1.82", 120, R.array.rn_1_82),
    ReleaseNote("1.81", 119, R.array.rn_1_81),
    ReleaseNote("1.80", 118, R.array.rn_1_80),
    ReleaseNote("1.79", 117, R.array.rn_1_79),
    ReleaseNote("1.78", 116, R.array.rn_1_78),
    ReleaseNote("1.77", 115, R.array.rn_1_77),
    ReleaseNote("1.76", 114, R.array.rn_1_76),
    ReleaseNote("1.75", 113, R.array.rn_1_75),
    ReleaseNote("1.74", 112, R.array.rn_1_74),
    ReleaseNote("1.73", 111, R.array.rn_1_73),
    ReleaseNote("1.72", 110, R.array.rn_1_72),
    ReleaseNote("1.71", 109, R.array.rn_1_71),
    ReleaseNote("1.70", 108, R.array.rn_1_70),
    ReleaseNote("1.69", 107, R.array.rn_1_69),
    ReleaseNote("1.68", 106, R.array.rn_1_68),
    ReleaseNote("1.67", 105, R.array.rn_1_67),
    ReleaseNote("1.66", 104, R.array.rn_1_66),
    ReleaseNote("1.65", 103, R.array.rn_1_65),
    ReleaseNote("1.64", 102, R.array.rn_1_64),
    ReleaseNote("1.63", 101, R.array.rn_1_63),
    ReleaseNote("1.62", 100, R.array.rn_1_62),
    ReleaseNote("1.61", 99, R.array.rn_1_61),
    ReleaseNote("1.60", 98, R.array.rn_1_60),
    ReleaseNote("1.59", 97, R.array.rn_1_59),
    ReleaseNote("1.58", 96, R.array.rn_1_58),
    ReleaseNote("1.57", 95, R.array.rn_1_57),
    ReleaseNote("1.56", 94, R.array.rn_1_56),
    ReleaseNote("1.55", 93, R.array.rn_1_55),
    ReleaseNote("1.54", 92, R.array.rn_1_54),
    ReleaseNote("1.53", 91, R.array.rn_1_53),
    ReleaseNote("1.52", 90, R.array.rn_1_52),
    ReleaseNote("1.51", 89, R.array.rn_1_51),
    ReleaseNote("1.50", 88, R.array.rn_1_50),
    ReleaseNote("1.49", 87, R.array.rn_1_49),
    ReleaseNote("1.48", 86, R.array.rn_1_48),
    ReleaseNote("1.47", 85, R.array.rn_1_47),
    ReleaseNote("1.46.2", 84, R.array.rn_1_46_2),
    ReleaseNote("1.46.1", 83, R.array.rn_1_46_1),
    ReleaseNote("1.46", 82, R.array.rn_1_46),
    ReleaseNote("1.45", 81, R.array.rn_1_45),
    ReleaseNote("1.44", 80, R.array.rn_1_44),
    ReleaseNote("1.43", 79, R.array.rn_1_43),
    ReleaseNote("1.42", 78, R.array.rn_1_42),
    ReleaseNote("1.41", 77, R.array.rn_1_41),
    ReleaseNote("1.40", 76, R.array.rn_1_40),
    ReleaseNote("1.39.2", 75, R.array.rn_1_39_2),
    ReleaseNote("1.39.1", 74, R.array.rn_1_39_1),
    ReleaseNote("1.39", 73, R.array.rn_1_39),
    ReleaseNote("1.38.1", 72, R.array.rn_1_38_1),
    ReleaseNote("1.38", 71, R.array.rn_1_38),
    ReleaseNote("1.37", 70, R.array.rn_1_37),
    ReleaseNote("1.36", 69, R.array.rn_1_36),
    ReleaseNote("1.35.3", 68, R.array.rn_1_35_3),
    ReleaseNote("1.35.2", 67, R.array.rn_1_35_2),
    ReleaseNote("1.35.1", 66, R.array.rn_1_35_1),
    ReleaseNote("1.35", 65, R.array.rn_1_35),
    ReleaseNote("1.34", 64, R.array.rn_1_34),
    ReleaseNote("1.33.1", 63, R.array.rn_1_33_1),
    ReleaseNote("1.33", 62, R.array.rn_1_33),
    ReleaseNote("1.32.1", 61, R.array.rn_1_32_1),
    ReleaseNote("1.32", 60, R.array.rn_1_32),
    ReleaseNote("1.31", 59, R.array.rn_1_31),
    ReleaseNote("1.30.1", 58, R.array.rn_1_30_1),
    ReleaseNote("1.30", 57, R.array.rn_1_30),
    ReleaseNote("1.29", 56, R.array.rn_1_29),
    ReleaseNote("1.28", 55, R.array.rn_1_28),
    ReleaseNote("1.27", 54, R.array.rn_1_27),
    ReleaseNote("1.26", 53, R.array.rn_1_26),
)

/** Notes to pop up after an update: every version newer than the last one seen. Coming from a version without notes: only the current one. */
fun notesToShow(seen: Int, current: Int, all: List<ReleaseNote> = RELEASES): List<ReleaseNote> = when {
    seen >= current -> emptyList()
    seen == 0 -> all.filter { it.code == current }
    else -> all.filter { it.code in (seen + 1)..current }
}

/** "What's new" popup: shown once after an update, and from Me > About. */
@Composable
fun ReleaseNotesDialog(s: AppState, list: List<ReleaseNote>, onDismiss: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    confirmButton = { TextButton(onDismiss) { Text(stringResource(R.string.ok)) } },
    icon = { CavyView(cavyLook(s, rememberNow(), ZoneId.systemDefault()), Modifier.size(72.dp)) },
    title = { Text(stringResource(R.string.whats_new)) },
    text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            for (r in list) {
                Text("CavyLife ${r.name}", Modifier.padding(top = 8.dp, bottom = 4.dp), style = MaterialTheme.typography.titleSmall, color = LocalAccentText.current)
                for (line in stringArrayResource(r.notes)) Text("• $line", Modifier.padding(bottom = 4.dp))
            }
        }
    },
)
