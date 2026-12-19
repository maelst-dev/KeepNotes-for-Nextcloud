package com.keepnc.ui.settings

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.keepnc.R
import com.keepnc.databinding.ItemContributorBinding

/**
 * RecyclerView adapter displaying opted-in community contributors using local monogram avatars.
 */
class ContributorAdapter(
    private val onContributorClick: (Contributor) -> Unit
) : ListAdapter<Contributor, ContributorAdapter.ViewHolder>(DIFF_CALLBACK) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemContributorBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class ViewHolder(
        private val binding: ItemContributorBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(contributor: Contributor) {
            val context = binding.root.context
            binding.tvContributorMonogram.text = contributor.monogram
            binding.tvContributorHandle.text = contributor.displayHandle
            binding.tvContributorRoles.text = contributor.roles.joinToString(" · ") { role ->
                context.getString(role.labelRes)
            }
            binding.root.contentDescription = context.getString(
                R.string.acknowledgments_open_profile_cd,
                contributor.displayHandle
            )
            binding.root.setOnClickListener {
                onContributorClick(contributor)
            }
        }
    }

    companion object {
        private val DIFF_CALLBACK = object : DiffUtil.ItemCallback<Contributor>() {
            override fun areItemsTheSame(oldItem: Contributor, newItem: Contributor): Boolean {
                return oldItem.githubUsername.equals(newItem.githubUsername, ignoreCase = true)
            }

            override fun areContentsTheSame(oldItem: Contributor, newItem: Contributor): Boolean {
                return oldItem == newItem
            }
        }
    }
}
