package com.example.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.data.ExpenseCategory
import com.example.data.PaymentMethod

fun ExpenseCategory.icon(): ImageVector = when (this) {
    ExpenseCategory.FOOD -> Icons.Rounded.Restaurant
    ExpenseCategory.GROCERIES -> Icons.Rounded.ShoppingCart
    ExpenseCategory.TRANSPORT -> Icons.Rounded.DirectionsBus
    ExpenseCategory.BILLS -> Icons.Rounded.ReceiptLong
    ExpenseCategory.HEALTH -> Icons.Rounded.LocalHospital
    ExpenseCategory.SHOPPING -> Icons.Rounded.ShoppingBag
    ExpenseCategory.EDUCATION -> Icons.Rounded.School
    ExpenseCategory.OTHER -> Icons.Rounded.MoreHoriz
}

fun PaymentMethod.icon(): ImageVector = when (this) {
    PaymentMethod.CASH -> Icons.Rounded.Payments
    PaymentMethod.PHONEPE -> Icons.Rounded.PhoneAndroid
    PaymentMethod.GPAY -> Icons.Rounded.Smartphone
    PaymentMethod.UPI -> Icons.Rounded.QrCode2
    PaymentMethod.CARD -> Icons.Rounded.CreditCard
    PaymentMethod.BANK -> Icons.Rounded.AccountBalance
}
