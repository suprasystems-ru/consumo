package ru.consumo.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.size
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import ru.consumo.app.domain.model.TransactionKind
import ru.consumo.app.ui.theme.ConsumoColors

@Composable
fun PanelModifier(): Modifier = Modifier
    .background(ConsumoColors.Panel, RoundedCornerShape(4.dp))
    .border(1.dp, ConsumoColors.Border, RoundedCornerShape(4.dp))

@Composable
fun NixieReadout(label: String, value: String, modifier: Modifier = Modifier, accent: Color = ConsumoColors.Nixie) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(ConsumoColors.ReadoutBackground, RoundedCornerShape(4.dp))
            .border(1.dp, ConsumoColors.Border, RoundedCornerShape(4.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Text(
            text = label.uppercase(),
            color = ConsumoColors.TextSecondary,
            fontSize = 11.sp,
            letterSpacing = 1.2.sp
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = value,
            color = accent,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 1.sp
        )
    }
}

@Composable
fun KindActionButton(
    text: String,
    kind: TransactionKind,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val bg = if (kind == TransactionKind.EXPENSE) ConsumoColors.ExpenseBg else ConsumoColors.IncomeBg
    val border = if (kind == TransactionKind.EXPENSE) ConsumoColors.Expense else ConsumoColors.Income
    val fg = if (kind == TransactionKind.EXPENSE) Color(0xFFFFD6CF) else Color(0xFFD3F3E3)
    Button(
        onClick = onClick,
        modifier = modifier.height(46.dp),
        shape = RoundedCornerShape(4.dp),
        border = BorderStroke(1.dp, border),
        colors = ButtonDefaults.buttonColors(containerColor = bg, contentColor = fg)
    ) {
        Text(text = text.uppercase(), fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
    }
}

@Composable
fun SignalButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = modifier.height(44.dp),
        shape = RoundedCornerShape(4.dp),
        colors = ButtonDefaults.buttonColors(containerColor = ConsumoColors.Signal, contentColor = Color.White)
    ) {
        Text(text = text.uppercase(), fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
    }
}

@Composable
fun OutlineButton(
    text: String,
    modifier: Modifier = Modifier,
    borderColor: Color = ConsumoColors.Border,
    contentColor: Color = ConsumoColors.TextPrimary,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        modifier = modifier.height(44.dp),
        shape = RoundedCornerShape(4.dp),
        border = BorderStroke(1.dp, borderColor),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 0.dp),
        colors = ButtonDefaults.buttonColors(containerColor = ConsumoColors.Elevated, contentColor = contentColor)
    ) {
        Text(text = text.uppercase(), fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
    }
}

@Composable
fun ConsumoTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    mono: Boolean = false,
    singleLine: Boolean = true,
    textStyle: TextStyle? = null
) {
    Box(
        modifier = modifier
            .background(ConsumoColors.ReadoutBackground, RoundedCornerShape(4.dp))
            .border(1.dp, ConsumoColors.Border, RoundedCornerShape(4.dp))
            .padding(horizontal = 12.dp, vertical = 11.dp)
    ) {
        if (value.isEmpty()) {
            Text(placeholder, color = ConsumoColors.TextSecondary.copy(alpha = 0.55f), fontSize = 14.sp)
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = singleLine,
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                keyboardType = if (mono) androidx.compose.ui.text.input.KeyboardType.Decimal else androidx.compose.ui.text.input.KeyboardType.Text
            ),
            textStyle = textStyle ?: TextStyle(
                color = ConsumoColors.TextPrimary,
                fontSize = 14.sp,
                fontFamily = if (mono) FontFamily.Monospace else FontFamily.SansSerif
            )
        )
    }
}

@Composable
fun <T> DropdownSelector(
    selectedLabel: String,
    options: List<Pair<T, String>>,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    var anchorWidthPx by remember { mutableStateOf(0) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val anchorWidthDp = with(density) { anchorWidthPx.toDp() }
    Box(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .onSizeChanged { anchorWidthPx = it.width }
                .background(ConsumoColors.ReadoutBackground, RoundedCornerShape(4.dp))
                .border(1.dp, ConsumoColors.Border, RoundedCornerShape(4.dp))
                .clickable { expanded = true }
                .padding(horizontal = 12.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(selectedLabel, color = ConsumoColors.TextPrimary, fontSize = 13.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text("▾", color = ConsumoColors.TextSecondary, fontSize = 12.sp)
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier
                .width(if (anchorWidthDp.value > 0f) anchorWidthDp else 180.dp)
                .background(ConsumoColors.DropdownBg),
            shape = RoundedCornerShape(4.dp),
            containerColor = ConsumoColors.DropdownBg,
            border = BorderStroke(1.dp, ConsumoColors.Signal.copy(alpha = 0.35f))
        ) {
            options.forEach { (value, label) ->
                DropdownMenuItem(
                    text = { Text(label, color = ConsumoColors.TextPrimary, fontSize = 13.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
                    onClick = {
                        expanded = false
                        onSelect(value)
                    }
                )
            }
        }
    }
}

@Composable
fun SheetDialog(
    onDismiss: () -> Unit,
    expandedHeight: Boolean = false,
    content: @Composable () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        val scrimInteraction = remember { MutableInteractionSource() }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .clickable(interactionSource = scrimInteraction, indication = null) { onDismiss() }
                .padding(top = if (expandedHeight) 12.dp else 24.dp, bottom = 8.dp),
            contentAlignment = Alignment.BottomCenter
        ) {
            val sheetInteraction = remember { MutableInteractionSource() }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(interactionSource = sheetInteraction, indication = null) {}
                    .background(ConsumoColors.Elevated, RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                    .border(1.dp, ConsumoColors.Signal, RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                    .padding(16.dp)
            ) {
                content()
            }
        }
    }
}

@Composable
fun SheetHeader(title: String, onClose: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title.uppercase(), color = ConsumoColors.TextPrimary, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, fontSize = 14.sp)
        CloseIconButton(onClick = onClose)
    }
}

@Composable
fun CloseIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = ConsumoColors.Signal
) {
    Box(
        modifier = modifier
            .size(width = 48.dp, height = 44.dp)
            .background(ConsumoColors.Elevated, RoundedCornerShape(4.dp))
            .border(1.dp, color, RoundedCornerShape(4.dp))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(16.dp)) {
            val stroke = 2.dp.toPx()
            drawLine(color, Offset(0f, 0f), Offset(size.width, size.height), strokeWidth = stroke, cap = StrokeCap.Round)
            drawLine(color, Offset(size.width, 0f), Offset(0f, size.height), strokeWidth = stroke, cap = StrokeCap.Round)
        }
    }
}

@Composable
fun AmountReadoutField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
    requestFocusOnStart: Boolean = false
) {
    val textFocus = focusRequester ?: remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    if (requestFocusOnStart) {
        LaunchedEffect(Unit) {
            runCatching { textFocus.requestFocus() }
            keyboard?.show()
        }
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(ConsumoColors.ReadoutBackground, RoundedCornerShape(4.dp))
            .border(1.dp, ConsumoColors.Border, RoundedCornerShape(4.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Text(
            text = label.uppercase(),
            color = ConsumoColors.TextSecondary,
            fontSize = 11.sp,
            letterSpacing = 1.2.sp
        )
        Spacer(Modifier.height(4.dp))
        Box {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    color = ConsumoColors.Nixie.copy(alpha = 0.45f),
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 1.sp
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(textFocus),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal
                ),
                textStyle = TextStyle(
                    color = ConsumoColors.Nixie,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 1.sp
                )
            )
        }
    }
}

@Composable
fun LabeledBlock(label: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier.fillMaxWidth()) {
        Text(label, color = ConsumoColors.TextSecondary, fontSize = 12.sp)
        Spacer(Modifier.height(6.dp))
        content()
    }
}

@Composable
fun Badge(
    text: String,
    active: Boolean = false,
    color: Color = ConsumoColors.TextSecondary,
    tint: Color? = null
) {
    val fg = when {
        tint != null -> tint
        active -> ConsumoColors.Nixie
        else -> color
    }
    val border = when {
        tint != null -> tint.copy(alpha = 0.55f)
        active -> ConsumoColors.Nixie.copy(alpha = 0.45f)
        else -> ConsumoColors.Border
    }
    Text(
        text = text.uppercase(),
        color = fg,
        fontSize = 10.sp,
        letterSpacing = 0.8.sp,
        modifier = Modifier
            .background(ConsumoColors.ReadoutBackground, RoundedCornerShape(2.dp))
            .border(1.dp, border, RoundedCornerShape(2.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    )
}

val IconChoices = listOf(
    "🚬", "🛒", "☕", "🚇", "🏠", "💊", "🎮", "⚡", "💼", "🎁", "🍕", "🧾",
    "🚗", "✈️", "🎬", "📱", "👕", "🐶", "📚", "💰", "🏦", "📈", "🍺", "⛽"
)
