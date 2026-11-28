package id.movio.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import id.movio.app.ui.theme.MovioColors
import id.movio.app.ui.theme.MovioRadius
import id.movio.app.ui.theme.MovioSpacing
import id.movio.app.ui.theme.MovioType

/**
 * Keadaan kosong baku (dok. 20): marka + pesan Bahasa Indonesia + SATU aksi
 * keluar. Tidak ada layar kosong tanpa pesan dan aksi.
 */
@Composable
fun EmptyState(
    title: String,
    message: String,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(MovioSpacing.ScreenPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        MovioMark(modifier = Modifier.size(72.dp))
        Spacer(modifier = Modifier.height(MovioSpacing.Xxl))
        Text(
            text = title,
            style = MovioType.Headline,
            color = MovioColors.TextPrimary,
        )
        Spacer(modifier = Modifier.height(MovioSpacing.Sm))
        Text(
            text = message,
            style = MovioType.Body,
            color = MovioColors.TextSecondary,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(MovioSpacing.Xxl))
        Button(
            onClick = onAction,
            shape = RoundedCornerShape(MovioRadius.Button),
            colors = ButtonDefaults.buttonColors(
                containerColor = MovioColors.Accent,
                contentColor = MovioColors.OnAccent,
            ),
            modifier = Modifier.height(MovioSpacing.Xxl + MovioSpacing.Xxl),
        ) {
            Text(text = actionLabel, style = MovioType.Label)
        }
    }
}
