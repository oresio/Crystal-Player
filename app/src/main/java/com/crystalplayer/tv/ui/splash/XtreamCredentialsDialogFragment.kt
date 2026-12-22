package com.crystalplayer.tv.ui.splash

import android.app.Dialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.EditText
import android.widget.TextView
import androidx.fragment.app.DialogFragment
import com.crystalplayer.tv.R

class XtreamCredentialsDialogFragment : DialogFragment() {
    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog =
        Dialog(requireContext(), android.R.style.Theme_Translucent_NoTitleBar_Fullscreen).apply {
            window?.setBackgroundDrawableResource(android.R.color.transparent)
            window?.setDimAmount(0.72f)
            window?.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View =
        inflater.inflate(R.layout.dialog_xtream_credentials_crystal, container, false)

    override fun onViewCreated(view: View, state: Bundle?) {
        val host = view.findViewById<EditText>(R.id.etHost)
        val user = view.findViewById<EditText>(R.id.etUsername)
        val pass = view.findViewById<EditText>(R.id.etPassword)
        val error = view.findViewById<TextView>(R.id.tvXtreamDialogError)
        val cancel = view.findViewById<TextView>(R.id.btnCancel)
        val save = view.findViewById<TextView>(R.id.btnSaveConnect)

        host.setText(arguments?.getString(ARG_HOST).orEmpty())
        user.setText(arguments?.getString(ARG_USER).orEmpty())
        pass.setText(arguments?.getString(ARG_PASS).orEmpty())

        listOf(cancel, save).forEach { button ->
            button.setOnFocusChangeListener { target, focused ->
                target.animate().scaleX(if (focused) 1.05f else 1f)
                    .scaleY(if (focused) 1.05f else 1f)
                    .translationZ(if (focused) 10f else 0f).setDuration(120L).start()
            }
        }
        cancel.setOnClickListener { dismiss() }
        save.setOnClickListener {
            val server = host.text.toString().trim().trimEnd('/')
            val username = user.text.toString().trim()
            val password = pass.text.toString()
            if (server.isBlank() || username.isBlank() || password.isBlank()) {
                error.setText(R.string.xtream_required_fields)
                error.visibility = View.VISIBLE
                (if (server.isBlank()) host else if (username.isBlank()) user else pass).requestFocus()
                return@setOnClickListener
            }
            parentFragmentManager.setFragmentResult(RESULT_KEY, Bundle().apply {
                putString(ARG_HOST, server)
                putString(ARG_USER, username)
                putString(ARG_PASS, password)
            })
            dismiss()
        }
        host.requestFocus()
    }

    companion object {
        const val RESULT_KEY = "crystal_xtream_credentials"
        const val ARG_HOST = "host"
        const val ARG_USER = "username"
        const val ARG_PASS = "password"

        fun newInstance(host: String?, username: String?, password: String?) =
            XtreamCredentialsDialogFragment().apply {
                arguments = Bundle().apply {
                    putString(ARG_HOST, host.orEmpty())
                    putString(ARG_USER, username.orEmpty())
                    putString(ARG_PASS, password.orEmpty())
                }
            }
    }
}