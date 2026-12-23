package com.example.voicewallet.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalConfiguration
import com.example.voicewallet.domain.CategoryConcepts
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.voicewallet.R
import com.example.voicewallet.data.Category
import androidx.compose.material3.AlertDialog
import com.example.voicewallet.data.CategoryEntity
import com.example.voicewallet.data.TxType
import com.example.voicewallet.domain.CategoryRules
import com.example.voicewallet.domain.FinanceError
import com.example.voicewallet.domain.OpResult

@Composable
private fun errorText(e: FinanceError): String = stringResource(
    when (e) {
        FinanceError.DUPLICATE_NAME -> R.string.category_exists
        FinanceError.CATEGORY_PROTECTED -> R.string.category_protected
        else -> R.string.name_required
    }
)

/** Управление категориями: свои, переименование и оформление встроенных, скрытие. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoriesSheet(vm: MainViewModel, onDismiss: () -> Unit) {
    val categories by vm.categories.collectAsStateWithLifecycle()
    var type by remember { mutableStateOf(TxType.EXPENSE) }
    var editing by remember { mutableStateOf<CategoryEntity?>(null) }
    var creating by remember { mutableStateOf(false) }
    val cs = MaterialTheme.colorScheme

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = cs.background,
        shape = SheetShape,
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(stringResource(R.string.categories_title), style = MaterialTheme.typography.titleLarge)
            TypeToggle(type, { type = it })

            Column(Modifier.fillMaxWidth().appCard(CardShape).clip(CardShape).padding(vertical = 4.dp)) {
            categories.filter { it.type == type }.sortedBy { it.sortOrder }.forEach { cat ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { editing = cat }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CategoryIcon(cat, size = 40.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            cat.title(),
                            style = MaterialTheme.typography.titleMedium,
                            color = if (cat.isHidden) cs.onSurfaceVariant else cs.onSurface,
                        )
                        if (cat.isHidden) {
                            Text(
                                stringResource(R.string.category_hidden),
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                            )
                        }
                    }
                    Icon(Icons.Rounded.Edit, contentDescription = null, tint = cs.onSurfaceVariant)
                }
            }

            }

            SecondaryButton(
                stringResource(R.string.add_category),
                onClick = { creating = true },
                modifier = Modifier.fillMaxWidth(),
                icon = Icons.Rounded.Add,
            )
        }
    }

    if (creating) {
        CategoryEditDialog(
            vm = vm, type = type, category = null,
            onDismiss = { creating = false },
        )
    }
    editing?.let { cat ->
        // Актуальная версия из БД (после скрытия/правки диалог не показывает устаревшие данные).
        val current = categories.firstOrNull { it.id == cat.id } ?: cat
        CategoryEditDialog(vm = vm, type = current.type, category = current, onDismiss = { editing = null })
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategoryEditDialog(
    vm: MainViewModel,
    type: TxType,
    category: CategoryEntity?,
    onDismiss: () -> Unit,
) {
    val isNew = category == null
    val language = LocalConfiguration.current.locales[0].language
    var name by remember {
        mutableStateOf(category?.let { CategoryConcepts.localizedName(it.id, it.customName, language) }.orEmpty())
    }
    var iconKey by remember { mutableStateOf(category?.iconKey ?: "star") }
    var color by remember { mutableStateOf(category?.colorArgb ?: CATEGORY_COLORS.first()) }
    var error by remember { mutableStateOf<FinanceError?>(null) }
    var deleting by remember { mutableStateOf(false) }
    val cs = MaterialTheme.colorScheme
    val defaultName = category?.copy(customName = null)?.title()

    // Для встроенной пустое поле = вернуть название по умолчанию; для новой имя обязательно.
    val canSave = !isNew || CategoryRules.normalizeName(name) != null

    FormSheet(
        title = stringResource(if (isNew) R.string.add_category else R.string.edit_category),
        confirmLabel = stringResource(R.string.save),
        confirmEnabled = canSave,
        onConfirm = {
            val onResult: (OpResult<*>) -> Unit = { r ->
                if (r is OpResult.Err) error = r.error else onDismiss()
            }
            if (category == null) vm.createCategory(name, type, iconKey, color, onResult)
            else vm.editCategory(category, name.ifBlank { null }, iconKey, color, onResult)
        },
        onDismiss = onDismiss,
    ) {
        AppTextField(
            value = name,
            onValueChange = { name = it; error = null },
            label = stringResource(R.string.category_name),
            placeholder = defaultName,
            error = error?.let { errorText(it) },
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CATEGORY_ICONS.forEach { (key, icon) ->
                Surface(
                    onClick = { iconKey = key },
                    shape = RoundedCornerShape(12.dp),
                    color = if (iconKey == key) Color(color).copy(alpha = 0.18f) else cs.surfaceContainer,
                    border = if (iconKey == key) BorderStroke(1.5.dp, Color(color)) else null,
                ) {
                    Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                        Icon(icon, contentDescription = null, tint = if (iconKey == key) Color(color) else cs.onSurfaceVariant)
                    }
                }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            CATEGORY_COLORS.forEach { c ->
                Box(
                    Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color(c))
                        .clickable { color = c },
                    contentAlignment = Alignment.Center,
                ) {
                    if (color == c) Box(Modifier.size(12.dp).clip(CircleShape).background(Color.White))
                }
            }
        }
        if (category != null) {
            val canHide = CategoryRules.canHide(category.id)
            TextButton(
                onClick = {
                    vm.setCategoryHidden(category.id, !category.isHidden) { r ->
                        if (r is OpResult.Err) error = r.error else onDismiss()
                    }
                },
                enabled = category.isHidden || canHide,
            ) {
                Text(stringResource(if (category.isHidden) R.string.category_show else R.string.category_hide))
            }
            if (!category.isBuiltIn) {
                TextButton(onClick = { deleting = true }) {
                    Text(stringResource(R.string.category_delete), color = appColors.expense)
                }
                if (deleting) DeleteCategoryDialog(vm, category, onCancel = { deleting = false }, onDeleted = onDismiss)
            }
            if (!canHide) {
                Text(
                    stringResource(R.string.category_protected),
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
            }
        }
    }
}

/** Удаление своей категории: сначала пользователь видит, куда перейдут операции. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DeleteCategoryDialog(vm: MainViewModel, category: CategoryEntity, onCancel: () -> Unit, onDeleted: () -> Unit) {
    val categories by vm.categories.collectAsStateWithLifecycle()
    val transactions by vm.transactions.collectAsStateWithLifecycle()
    var target by remember { mutableStateOf(Category.defaultFor(category.type).key) }
    val count = transactions.count { it.categoryKey == category.id }

    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(R.string.category_delete_title, category.title())) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.category_delete_text, count))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    categories.filter { it.type == category.type && it.id != category.id && !it.isHidden }.forEach { c ->
                        Pill(c.title(), selected = target == c.id, onClick = { target = c.id })
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { vm.deleteCategory(category.id, target) { if (it is OpResult.Ok) onDeleted() else onCancel() } }) {
                Text(stringResource(R.string.delete), color = appColors.expense)
            }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) } },
    )
}
