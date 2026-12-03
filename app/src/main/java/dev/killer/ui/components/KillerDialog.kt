package dev.killer.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import dev.killer.ui.theme.KillerColors
import dev.killer.ui.theme.KillerType

/**
 * Slice 16 (D) — dialogs in the app's own language: a dark card on the
 * depth canvas, a bold title, and big buttons (PrimaryButton 64dp /
 * OutlineButton 60dp) supplied by the caller. No plain Material box with
 * tiny text buttons.
 */
@Composable
fun KillerDialog(
    onDismissRequest: () -> Unit,
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(onDismissRequest = onDismissRequest) {
        KillerCard {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = title,
                    color = KillerColors.TextPrimary,
                    fontSize = KillerType.CardTitle,
                    fontWeight = FontWeight.ExtraBold,
                )
                Spacer(Modifier.height(8.dp))
                content()
            }
        }
    }
}
