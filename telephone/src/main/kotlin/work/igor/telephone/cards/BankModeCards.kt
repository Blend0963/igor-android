package work.igor.telephone.cards

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.BankModeCard
import work.igor.commun.BankRow
import work.igor.commun.BankShow
import work.igor.commun.OpLine
import work.igor.commun.TileSpec
import work.igor.commun.bankAccounts
import work.igor.commun.bankBudgets
import work.igor.commun.bankCategories
import work.igor.commun.bankOperations
import work.igor.commun.bankSelected
import work.igor.commun.money
import work.igor.commun.selectCall
import work.igor.telephone.Haptics
import work.igor.telephone.IgorColors
import work.igor.telephone.MdiIcon

private val small = text.copy(fontSize = 12.sp, color = IgorColors.pale)

/** The bank card's other modes, as the wall draws them. */
@Composable
fun BankModeView(card: BankModeCard, env: CardEnv) {
    when (card.show) {
        BankShow.Categories -> BankCategoriesView(card, env)
        BankShow.Operations -> BankOperationsView(card, env)
        BankShow.Selected -> BankSelectedView(card, env)
        BankShow.Budgets -> BankBudgetsView(card, env)
        BankShow.Accounts -> BankAccountsView(card, env)
    }
}

@Composable
private fun Head(title: String, side: String) {
    Row(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
        Text(title, style = text.copy(color = IgorColors.pale, fontSize = 13.sp), modifier = Modifier.weight(1f), maxLines = 1)
        if (side.isNotBlank()) Text(side, style = small)
    }
}

@Composable
private fun BankLine(r: BankRow, onClick: (() -> Unit)?) {
    val view = LocalView.current
    Column(
        Modifier.fillMaxWidth().let { m -> if (onClick != null) m.clickable(role = Role.Button) { Haptics.touch(view); onClick() } else m }.padding(vertical = 5.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (r.icon != null) { MdiIcon(r.icon, levelColor(r.level, IgorColors.pale), 18.dp); Spacer(Modifier.width(8.dp)) }
            Text(r.name, style = text.copy(fontSize = 14.sp), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(r.amount, style = text.copy(fontSize = 14.sp, color = if (r.negative) CardColors.bad else IgorColors.texte), maxLines = 1)
        }
        if (r.share > 0f) Meter(r.share, levelColor(r.level, CardColors.acc), Modifier.padding(top = 3.dp))
        if (r.detail.isNotBlank()) Text(r.detail, style = small.copy(fontSize = 11.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Spending by category; a touch shows its operations (through the filter) or the category itself. */
@Composable
private fun BankCategoriesView(card: BankModeCard, env: CardEnv) {
    val look = bankCategories(card, env.states)
    Frame(null) {
        Head(card.title ?: "dépenses du mois", look.side)
        look.empty?.let { Quiet(it) }
        look.rows.forEach { r ->
            BankLine(r) {
                val filter = card.filter?.let(env.states::get)
                val call = filter?.let { f -> r.option?.let { selectCall(f, it) } }
                if (call != null && card.operations != null) { env.onCall(call); env.onGo(card.operations!!) }
                else env.onLong(TileSpec(r.entity, r.name, r.icon))
            }
        }
        MoreLink(card.more, env)
    }
}

@Composable
private fun BankOperationsView(card: BankModeCard, env: CardEnv) {
    val look = bankOperations(card, env.states)
    Frame(null) {
        Head(card.title ?: "opérations", look.side)
        look.summary?.let { Text(it, style = small, modifier = Modifier.padding(bottom = 4.dp)) }
        look.empty?.let { Quiet(it) }
        look.lines.forEach { l ->
            when (l) {
                is OpLine.Day -> Text(l.text, style = small.copy(color = IgorColors.sourd), modifier = Modifier.padding(top = 8.dp))
                is OpLine.Op -> Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (l.icon != null) { MdiIcon(l.icon, IgorColors.pale, 18.dp); Spacer(Modifier.width(8.dp)) }
                    Column(Modifier.weight(1f)) {
                        Text(l.name, style = text.copy(fontSize = 14.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (l.detail.isNotBlank()) Text(l.detail, style = small.copy(fontSize = 11.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(l.amount, style = text.copy(fontSize = 14.sp, color = if (l.positive) CardColors.ok else IgorColors.texte))
                }
            }
        }
        MoreLink(card.more, env)
    }
}

@Composable
private fun BankSelectedView(card: BankModeCard, env: CardEnv) {
    val look = bankSelected(card, env.states)
    Frame(card.title) {
        if (look == null) { Quiet("Aucune opération choisie."); return@Frame }
        Text(look.amount, style = text.copy(fontSize = 28.sp, fontWeight = FontWeight.Light, color = if (look.positive) CardColors.ok else IgorColors.texte))
        Text(look.name, style = text.copy(fontSize = 15.sp))
        if (look.sub.isNotBlank()) Text(look.sub, style = small)
        look.facts.forEach { (k, v) ->
            Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                Text(k, style = small, modifier = Modifier.weight(1f))
                Text(v, style = text.copy(fontSize = 13.sp))
            }
        }
        look.label?.let { Text(it, style = small.copy(color = IgorColors.sourd), modifier = Modifier.padding(top = 6.dp)) }
    }
}

/** What is left of the budgets; a touch on a category with its budget entity sets it. */
@Composable
private fun BankBudgetsView(card: BankModeCard, env: CardEnv) {
    val look = bankBudgets(card, env.states, env.now().toLocalDate())
    Frame(null) {
        Head(card.title ?: "budgets", look.side)
        if (look.head != null) {
            Text(look.headLabel ?: "", style = small)
            Text(look.head ?: "", style = text.copy(fontSize = 28.sp, fontWeight = FontWeight.Light, color = levelColor(look.headLevel)))
            look.headSub?.let { Text(it, style = small) }
            Meter(look.headShare, levelColor(look.headLevel, CardColors.acc), Modifier.padding(top = 4.dp, bottom = 6.dp))
        }
        look.empty?.let { Quiet(it) }
        look.rows.forEach { r -> BankLine(r, r.budget?.let { b -> { env.onLong(TileSpec(b, r.name, r.icon)) } }) }
        MoreLink(card.more, env)
    }
}

@Composable
private fun BankAccountsView(card: BankModeCard, env: CardEnv) {
    val accounts = bankAccounts(card, env.states)
    Frame(card.title ?: "comptes") {
        if (accounts.isEmpty()) Quiet("Aucun compte.")
        accounts.forEach { a ->
            val ref = card.accounts.firstOrNull { it.name == a.name }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(a.name, style = text.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold), modifier = Modifier.weight(1f))
                ref?.balance?.let { b -> Text(money(env.states[b]?.state?.toDoubleOrNull()), style = text.copy(fontSize = 15.sp)) }
            }
            Text(a.sub, style = small)
            a.rows.forEach { (k, v, share) ->
                Column(Modifier.padding(top = 4.dp)) {
                    Row { Text(k, style = text.copy(fontSize = 13.sp), modifier = Modifier.weight(1f), maxLines = 1); Text(v, style = small) }
                    Meter(share, CardColors.acc, Modifier.padding(top = 2.dp))
                }
            }
        }
        MoreLink(card.more, env)
    }
}
