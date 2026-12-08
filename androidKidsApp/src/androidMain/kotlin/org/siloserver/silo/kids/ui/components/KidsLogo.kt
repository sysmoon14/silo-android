package org.siloserver.silo.kids.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.siloserver.silo.kids.R
import org.siloserver.silo.kids.ui.theme.Fredoka
import org.siloserver.silo.kids.ui.theme.KidsColors

/** The mark beside the app's name. */
@Composable
fun KidsLogo(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painter = painterResource(R.drawable.ic_kids_logo),
            contentDescription = null,
            modifier = Modifier.height(48.dp),
        )
        Text(
            text = stringResource(R.string.app_name),
            fontFamily = Fredoka,
            fontWeight = FontWeight.SemiBold,
            fontSize = 28.sp,
            color = KidsColors.White,
        )
    }
}
