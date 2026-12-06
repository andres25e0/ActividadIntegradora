package com.example.ep3

import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.ep3.modelo.Favorito

// Lista de favoritos. ListAdapter compara la lista nueva con la anterior y solo actualiza las
// tarjetas que cambiaron, por ejemplo la que se acaba de eliminar.
class FavoritoAdapter(
    private val onEliminarClick: (Favorito) -> Unit
) : ListAdapter<Favorito, FavoritoAdapter.FavoritoViewHolder>(COMPARADOR) {

    private var modoOscuro = false

    class FavoritoViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val root: LinearLayout = view.findViewById(R.id.rootLayout)
        val tvTipo: TextView = view.findViewById(R.id.tvItemTipo)
        val tvContenido: TextView = view.findViewById(R.id.tvItemContenido)
        val btnEliminar: ImageButton = view.findViewById(R.id.btnEliminar)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): FavoritoViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_favorito, parent, false)
        return FavoritoViewHolder(view)
    }

    override fun onBindViewHolder(holder: FavoritoViewHolder, position: Int) {
        val favorito = getItem(position)
        holder.tvTipo.text = favorito.tipo
        holder.tvContenido.text = favorito.contenido

        val context = holder.itemView.context
        if (modoOscuro) {
            holder.root.setBackgroundColor(Color.DKGRAY)
            holder.tvTipo.setTextColor(Color.WHITE)
            holder.tvContenido.setTextColor(Color.LTGRAY)
            holder.btnEliminar.setColorFilter(Color.WHITE)
        } else {
            holder.root.setBackgroundColor(Color.WHITE)
            holder.tvTipo.setTextColor(ContextCompat.getColor(context, R.color.morado))
            holder.tvContenido.setTextColor(ContextCompat.getColor(context, R.color.texto))
            holder.btnEliminar.clearColorFilter()
        }

        holder.btnEliminar.setOnClickListener {
            onEliminarClick(favorito)
        }
    }

    // Solo cambian los colores: se vuelven a dibujar las tarjetas sin recargar la lista.
    fun setModoOscuro(oscuro: Boolean) {
        if (modoOscuro != oscuro) {
            modoOscuro = oscuro
            notifyItemRangeChanged(0, itemCount)
        }
    }

    companion object {
        // Dos favoritos son el mismo si tienen el mismo id; si además coinciden todos sus datos, su
        // tarjeta no se vuelve a dibujar.
        private val COMPARADOR = object : DiffUtil.ItemCallback<Favorito>() {
            override fun areItemsTheSame(oldItem: Favorito, newItem: Favorito) = oldItem.id == newItem.id
            override fun areContentsTheSame(oldItem: Favorito, newItem: Favorito) = oldItem == newItem
        }
    }
}
