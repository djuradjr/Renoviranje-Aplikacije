package com.example.stayfree.ui.blockapps

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.stayfree.R
import com.example.stayfree.databinding.ItemBlockAppBinding
import com.example.stayfree.databinding.ItemContentTargetRowBinding
import com.example.stayfree.domain.cleanfeed.CleanNetwork
import com.example.stayfree.domain.cleanfeed.ScrollBudget
import com.example.stayfree.ui.cleanfeed.CleanFeedTexts
import com.example.stayfree.util.AppInfoUtils

class BlockAppsAdapter(
    private val onToggle: (packageName: String, blocked: Boolean) -> Unit,
    private val onLimitChange: (packageName: String, minutes: Int, increase: Boolean) -> Unit,
    private val onContentToggle: (targetId: String, enabled: Boolean) -> Unit,
    private val onContentLimitChange: (targetId: String, minutes: Int, increase: Boolean) -> Unit,
    private val onCleanFeedOpen: (CleanNetwork) -> Unit,
    private val onCleanFeedLimitChange: (CleanNetwork, posts: Int, increase: Boolean) -> Unit,
    private val onCleanFeedPauseChange: (CleanNetwork, minutes: Int, loosen: Boolean) -> Unit,
    private val onCleanFeedSessionsChange: (CleanNetwork, sessions: Int, loosen: Boolean) -> Unit,
    /** "Messages only" switched; turning it off is loosening. */
    private val onCleanFeedMessagesOnlyChange: (CleanNetwork, on: Boolean) -> Unit,
    private val onCleanFeedDailyChange: (CleanNetwork, minutes: Int, loosen: Boolean) -> Unit
): ListAdapter<BlockAppItem, BlockAppsAdapter.ViewHolder>(DIFF) {

    // Expanded app rows — UI-only state, intentionally not persisted.
    private val expandedPkgs = mutableSetOf<String>()

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemBlockAppBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class ViewHolder(private val binding: ItemBlockAppBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: BlockAppItem) {
            binding.tvAppName.text = item.appName
            val icon = AppInfoUtils.getAppIcon(binding.root.context, item.packageName)
            if (icon != null) binding.ivAppIcon.setImageDrawable(icon)

            val expandable = item.contentTargets.isNotEmpty() || item.cleanNetwork != null
            val expanded = expandable && item.packageName in expandedPkgs
            binding.btnExpand.visibility = if (expandable) View.VISIBLE else View.GONE
            binding.switchActive.visibility = if (expandable) View.GONE else View.VISIBLE
            binding.expandableContent.visibility = if (expanded) View.VISIBLE else View.GONE
            binding.btnExpand.rotation = if (expanded) 180f else 0f
            binding.btnExpand.setOnClickListener {
                val pos = bindingAdapterPosition
                if (pos == RecyclerView.NO_POSITION) return@setOnClickListener
                if (item.packageName in expandedPkgs) expandedPkgs.remove(item.packageName)
                else expandedPkgs.add(item.packageName)
                notifyItemChanged(pos)
            }

            // The full-block switch lives in the header for plain apps and inside
            // the expansion for expandable ones — same preference key.
            val fullBlockSwitch = if (expandable) binding.switchFullBlock else binding.switchActive
            // Detach the recycled listener before setting state so restoring the
            // switch position doesn't fire a spurious toggle.
            fullBlockSwitch.setOnCheckedChangeListener(null)
            fullBlockSwitch.isChecked = item.isBlocked
            fullBlockSwitch.setOnCheckedChangeListener { btn, checked ->
                if (btn.isPressed) onToggle(item.packageName, checked)
            }

            bindCleanFeed(item, expanded)
            bindLimitStepper(item, expanded)
            if (expanded) bindContentTargets(item) else binding.contentTargetsContainer.removeAllViews()
        }

        private fun bindLimitStepper(item: BlockAppItem, expanded: Boolean) {
            val expandable = item.contentTargets.isNotEmpty() || item.cleanNetwork != null
            val visible = item.isBlocked && (!expandable || expanded)
            binding.cardLimit.visibility = if (visible) View.VISIBLE else View.GONE
            if (!visible) return

            binding.tvLimitValue.text = formatLimit(item.limitMinutes)

            // A stored value that fell off the ladder still displays as-is; stepping
            // from it snaps to the nearest preset.
            val idx = nearestStepIndex(LIMIT_STEPS, item.limitMinutes)
            bindArrow(binding.btnLimitDown, enabled = idx > 0) {
                onLimitChange(item.packageName, LIMIT_STEPS[idx - 1], false)
            }
            bindArrow(binding.btnLimitUp, enabled = idx < LIMIT_STEPS.lastIndex) {
                onLimitChange(item.packageName, LIMIT_STEPS[idx + 1], true)
            }
        }

        private fun bindCleanFeed(item: BlockAppItem, expanded: Boolean) {
            val rules = item.cleanFeedRules
            val network = item.cleanNetwork
            binding.cardCleanFeed.visibility = if (expanded && rules != null && network != null) View.VISIBLE else View.GONE
            if (!expanded || rules == null || network == null) return
            val ctx = binding.root.context
            val texts = CleanFeedTexts.of(network)
            binding.tvCleanTitle.setText(texts.title)
            binding.tvCleanSubtitle.setText(texts.subtitle)
            binding.tvCleanNote.setText(texts.note)
            // "Messages only": the session limits don't apply, so they grey out.
            val messagesOnly = network.supportsMessagesOnly && rules.messagesOnly
            binding.rowCleanMessagesOnly.visibility = if (network.supportsMessagesOnly) View.VISIBLE else View.GONE
            binding.rowCleanMessagesOnly.isActivated = messagesOnly
            binding.cbCleanMessagesOnly.isChecked = messagesOnly
            binding.rowCleanMessagesOnly.setOnClickListener { onCleanFeedMessagesOnlyChange(network, !messagesOnly) }
            binding.cbCleanMessagesOnly.setOnClickListener {
                // The stored value decides what the box shows; the click only asks.
                binding.cbCleanMessagesOnly.isChecked = messagesOnly
                onCleanFeedMessagesOnlyChange(network, !messagesOnly)
            }
            val limitsAlpha = if (messagesOnly) DISABLED_ALPHA else 1f
            binding.rowCleanLimit.alpha = limitsAlpha
            binding.rowCleanPause.alpha = limitsAlpha
            binding.rowCleanSessions.alpha = limitsAlpha
            binding.rowCleanDaily.alpha = limitsAlpha
            binding.btnCleanFeedOpen.setText(if (messagesOnly) R.string.clean_feed_open_messages else texts.open)
            binding.tvCleanLimitLabel.setText(texts.limitLabel)
            binding.btnCleanLimitDown.contentDescription = ctx.getString(texts.limitDownCd)
            binding.btnCleanLimitUp.contentDescription = ctx.getString(texts.limitUpCd)
            binding.tvCleanLimitValue.text = rules.limit.toString()
            val steps = network.limitSteps
            val idx = nearestStepIndex(steps, rules.limit)
            bindArrow(binding.btnCleanLimitDown, enabled = !messagesOnly && idx > 0) {
                onCleanFeedLimitChange(network, steps[idx - 1], false)
            }
            bindArrow(binding.btnCleanLimitUp, enabled = !messagesOnly && idx < steps.lastIndex) {
                onCleanFeedLimitChange(network, steps[idx + 1], true)
            }

            // A shorter pause is loosening.
            val pauses = ScrollBudget.PAUSE_STEPS
            val p = nearestStepIndex(pauses, rules.pauseMinutes)
            binding.tvCleanPauseValue.text = ctx.getString(R.string.block_app_limit_minutes, pauses[p])
            bindArrow(binding.btnCleanPauseDown, enabled = !messagesOnly && p > 0) { onCleanFeedPauseChange(network, pauses[p - 1], true) }
            bindArrow(binding.btnCleanPauseUp, enabled = !messagesOnly && p < pauses.lastIndex) {
                onCleanFeedPauseChange(network, pauses[p + 1], false)
            }

            // The ladder runs from strict to "no limit" (0): every step up is loosening.
            val sessions = ScrollBudget.SESSIONS_STEPS
            val s = sessions.indexOf(rules.sessionsPerDay).takeIf { it >= 0 } ?: sessions.lastIndex
            binding.tvCleanSessionsValue.text = if (sessions[s] == 0) ctx.getString(R.string.clean_feed_sessions_unlimited)
                else sessions[s].toString()
            bindArrow(binding.btnCleanSessionsDown, enabled = !messagesOnly && s > 0) { onCleanFeedSessionsChange(network, sessions[s - 1], false) }
            bindArrow(binding.btnCleanSessionsUp, enabled = !messagesOnly && s < sessions.lastIndex) {
                onCleanFeedSessionsChange(network, sessions[s + 1], true)
            }
            // Daily time: the ladder runs from strict to "no limit" (0), like sessions.
            binding.rowCleanDaily.visibility = if (network.supportsMessagesOnly) View.VISIBLE else View.GONE
            if (network.supportsMessagesOnly) {
                val daily = ScrollBudget.DAILY_MINUTES_STEPS
                val d = daily.indexOf(rules.dailyMinutes).takeIf { it >= 0 } ?: daily.lastIndex
                binding.tvCleanDailyValue.text = if (daily[d] == 0) ctx.getString(R.string.clean_feed_sessions_unlimited)
                    else ctx.getString(R.string.block_app_limit_minutes, daily[d])
                bindArrow(binding.btnCleanDailyDown, enabled = !messagesOnly && d > 0) {
                    onCleanFeedDailyChange(network, daily[d - 1], false)
                }
                bindArrow(binding.btnCleanDailyUp, enabled = !messagesOnly && d < daily.lastIndex) {
                    onCleanFeedDailyChange(network, daily[d + 1], true)
                }
            }
            binding.btnCleanFeedOpen.setOnClickListener { onCleanFeedOpen(network) }
        }

        private fun bindContentTargets(item: BlockAppItem) {
            val container = binding.contentTargetsContainer
            container.removeAllViews()
            val inflater = LayoutInflater.from(container.context)
            for (target in item.contentTargets) {
                val row = ItemContentTargetRowBinding.inflate(inflater, container, true)
                row.tvTargetName.text =
                    container.context.getString(R.string.block_content_toggle, target.displayName)

                row.switchTarget.setOnCheckedChangeListener(null)
                row.switchTarget.isChecked = target.enabled
                row.switchTarget.setOnCheckedChangeListener { btn, checked ->
                    if (btn.isPressed) onContentToggle(target.id, checked)
                }

                row.cardTargetLimit.visibility = if (target.enabled) View.VISIBLE else View.GONE
                if (target.enabled) {
                    row.tvTargetLimitValue.text = formatLimit(target.limitMinutes)
                    val idx = nearestStepIndex(CONTENT_LIMIT_STEPS, target.limitMinutes)
                    bindArrow(row.btnTargetLimitDown, enabled = idx > 0) {
                        onContentLimitChange(target.id, CONTENT_LIMIT_STEPS[idx - 1], false)
                    }
                    bindArrow(row.btnTargetLimitUp, enabled = idx < CONTENT_LIMIT_STEPS.lastIndex) {
                        onContentLimitChange(target.id, CONTENT_LIMIT_STEPS[idx + 1], true)
                    }
                }
            }
        }

        private fun formatLimit(minutes: Int): String = if (minutes <= 0) {
            binding.root.context.getString(R.string.block_app_limit_block_now)
        } else {
            binding.root.context.getString(R.string.block_app_limit_minutes, minutes)
        }

        private fun bindArrow(button: ImageButton, enabled: Boolean, onClick: () -> Unit) {
            button.isEnabled = enabled
            button.alpha = if (enabled) 1f else 0.3f
            button.setOnClickListener { if (enabled) onClick() }
        }
    }

    companion object {
        /** Rows that don't apply right now (the limits under "Messages only"). */
        private const val DISABLED_ALPHA = 0.38f

        /** Allowed whole-app daily-limit values in minutes; 0 = block immediately. */
        val LIMIT_STEPS = listOf(0, 5, 10, 15, 30, 45, 60, 90, 120, 180)

        /** Allowed per-content-target daily-limit values in minutes. */
        val CONTENT_LIMIT_STEPS = listOf(0, 5, 10, 15, 30, 45, 60)

        private fun nearestStepIndex(steps: List<Int>, minutes: Int): Int {
            val exact = steps.indexOf(minutes)
            if (exact >= 0) return exact
            return steps.indices.minByOrNull { kotlin.math.abs(steps[it] - minutes) } ?: 0
        }

        val DIFF = object : DiffUtil.ItemCallback<BlockAppItem>() {
            override fun areItemsTheSame(a: BlockAppItem, b: BlockAppItem) = a.packageName == b.packageName
            override fun areContentsTheSame(a: BlockAppItem, b: BlockAppItem) = a == b
        }
    }
}
