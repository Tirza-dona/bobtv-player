package com.tirzadona.bobtv

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

class BrowseActivity : AppCompatActivity() {
    private lateinit var session: Session
    private var kind: Kind = Kind.LIVE

    private lateinit var modeLiveBtn: Button
    private lateinit var modeMovieBtn: Button
    private lateinit var modeSeriesBtn: Button
    private lateinit var searchInput: EditText
    private lateinit var statusText: TextView
    private lateinit var progress: ProgressBar
    private lateinit var catList: RecyclerView
    private lateinit var itemGrid: RecyclerView

    private val catAdapter = CategoryAdapter { cat -> onCategory(cat) }
    private val itemAdapter = ItemAdapter({ item -> onItem(item) }, { item -> toggleFav(item) })

    private var categories: List<Category> = emptyList()
    private var allItems: List<Item> = emptyList()
    private var m3uEntries: List<M3uEntry> = emptyList()
    private var currentCatName: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val s = SessionStore.load(this)
        if (s == null) {
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
            return
        }
        session = s
        setContentView(R.layout.activity_browse)

        modeLiveBtn = findViewById(R.id.modeLiveBtn)
        modeMovieBtn = findViewById(R.id.modeMovieBtn)
        modeSeriesBtn = findViewById(R.id.modeSeriesBtn)
        searchInput = findViewById(R.id.searchInput)
        statusText = findViewById(R.id.statusText)
        progress = findViewById(R.id.progress)
        catList = findViewById(R.id.catList)
        itemGrid = findViewById(R.id.itemGrid)

        catList.layoutManager = LinearLayoutManager(this)
        catList.adapter = catAdapter

        val span = ((resources.displayMetrics.widthPixels / resources.displayMetrics.density) / 165).toInt().coerceIn(2, 6)
        itemGrid.layoutManager = GridLayoutManager(this, span)
        itemGrid.adapter = itemAdapter
        itemGrid.setHasFixedSize(true)

        modeLiveBtn.setOnClickListener { setKind(Kind.LIVE) }
        modeMovieBtn.setOnClickListener { setKind(Kind.MOVIE) }
        modeSeriesBtn.setOnClickListener { setKind(Kind.SERIES) }

        findViewById<Button>(R.id.accountBtn).setOnClickListener {
            SessionStore.clear(this)
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
        }

        searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(c: CharSequence?, a: Int, b: Int, n: Int) {}
            override fun onTextChanged(c: CharSequence?, a: Int, b: Int, n: Int) { applyFilter() }
            override fun afterTextChanged(e: Editable?) {}
        })

        setKind(Kind.LIVE)
        modeLiveBtn.requestFocus()
    }

    private fun modeButtons() {
        val def = getColorCompat(R.color.txt)
        val on = getColorCompat(R.color.accent)
        modeLiveBtn.setTextColor(if (kind == Kind.LIVE) on else def)
        modeMovieBtn.setTextColor(if (kind == Kind.MOVIE) on else def)
        modeSeriesBtn.setTextColor(if (kind == Kind.SERIES) on else def)
    }

    private fun getColorCompat(res: Int): Int =
        if (android.os.Build.VERSION.SDK_INT >= 23) getColor(res) else resources.getColor(res)

    private fun setKind(k: Kind) {
        kind = k
        if (session.mode == "m3u") {
            modeButtons()
            searchInput.setText("")
            loadM3u()
            return
        }
        modeButtons()
        searchInput.setText("")
        allItems = emptyList()
        itemAdapter.submit(emptyList())
        catAdapter.submit(emptyList())
        setStatus("Carregando categorias...")
        Thread {
            try {
                val cats = Xtream.categories(session, k)
                runOnUiThread {
                    categories = cats
                    catAdapter.submit(catsWithExtras(cats))
                    if (cats.isEmpty()) {
                        setStatus("Nenhuma categoria encontrada neste provedor.")
                    } else {
                        onCategory(cats.first())
                    }
                }
            } catch (e: Exception) {
                runOnUiThread { setStatus("Erro ao carregar: ${e.message}") }
            }
        }.start()
    }

    private fun loadM3u() {
        allItems = emptyList()
        itemAdapter.submit(emptyList())
        catAdapter.submit(emptyList())
        setStatus("Carregando suas listas M3U...")
        Thread {
            try {
                val urls = session.m3uUrls.split('\n', ';').map { it.trim() }.filter { it.isNotBlank() }
                val byUrl = LinkedHashMap<String, M3uEntry>()
                for (u in urls) {
                    for (e in M3uParser.parse(Xtream.getText(u))) {
                        if (!byUrl.containsKey(e.url)) byUrl[e.url] = e
                    }
                }
                val entries = byUrl.values.toList()
                runOnUiThread {
                    kind = Kind.LIVE
                    modeButtons()
                    m3uEntries = entries
                    val groups = entries.map { it.group }.distinct()
                    categories = groups.map { Category(it, it) }
                    catAdapter.submit(catsWithExtras(categories))
                    if (groups.isEmpty()) {
                        setStatus("Nenhum canal nessas listas.")
                    } else {
                        onCategory(categories.first())
                    }
                }
            } catch (e: Exception) {
                runOnUiThread { setStatus("Erro ao carregar listas: ${e.message}") }
            }
        }.start()
    }

    private fun catsWithExtras(cats: List<Category>): List<Category> {
        val pre = ArrayList<Category>()
        pre.add(Category("__favs__", "★ Favoritos"))
        if (ContinueStore.load(this) != null) {
            pre.add(Category("__continue__", "▶ Continuar assistindo"))
        }
        return pre + cats
    }

    private fun onCategory(cat: Category) {
        catAdapter.select(cat.id)
        currentCatName = cat.name
        if (cat.id == "__favs__") {
            allItems = FavoritesStore.load(this, kind)
            applyFilter()
            return
        }
        if (cat.id == "__continue__") {
            val it = ContinueStore.load(this)
            allItems = if (it != null) listOf(it) else emptyList()
            applyFilter()
            return
        }
        if (session.mode == "m3u") {
            setStatus("Carregando ${cat.name}...")
            allItems = m3uEntries.filter { it.group == cat.id }.map {
                Item(it.url, it.name, it.logo, it.group, Kind.LIVE, "", it.url)
            }
            applyFilter()
            return
        }
        setStatus("Carregando ${cat.name}...")
        Thread {
            try {
                val items = Xtream.items(session, kind, cat.id)
                runOnUiThread {
                    allItems = items
                    applyFilter()
                }
            } catch (e: Exception) {
                runOnUiThread { setStatus("Erro ao carregar ${cat.name}: ${e.message}") }
            }
        }.start()
    }

    private fun applyFilter() {
        val q = searchInput.text.toString().trim().lowercase()
        val list = if (q.isBlank()) allItems else allItems.filter {
            it.name.lowercase().contains(q)
        }
        itemAdapter.submit(list)
        val base = if (currentCatName.isNotBlank()) "$currentCatName • " else ""
        setStatus("$base${list.size} itens" + if (q.isNotBlank()) " (busca: $q)" else "")
    }

    private fun setStatus(msg: String) {
        statusText.text = msg
    }

    private fun setLoading(on: Boolean) {
        progress.visibility = if (on) View.VISIBLE else View.GONE
    }

    private fun onItem(item: Item) {
        when (item.kind) {
            Kind.LIVE -> {
                val u = item.url.ifBlank { Xtream.liveUrl(session, item) }
                val cont = ContinueStore.load(this)
                val resume = if (cont != null && cont.url == u) ContinueStore.pos(this) else 0L
                play(u, item.name, if (session.mode == "xtream") item.id else "", resume)
            }
            Kind.MOVIE -> play(Xtream.movieUrl(session, item), item.name)
            Kind.SERIES -> {
                val i = Intent(this, EpisodesActivity::class.java)
                i.putExtra("series_id", item.id)
                i.putExtra("title", item.name)
                i.putExtra("poster", item.icon)
                startActivity(i)
            }
        }
    }

    private fun toggleFav(item: Item) {
        if (currentCatName == "▶ Continuar assistindo") {
            ContinueStore.clear(this)
            allItems = emptyList()
            applyFilter()
            Toast.makeText(this, "Continuar assistindo limpo", Toast.LENGTH_SHORT).show()
            return
        }
        val added = FavoritesStore.toggle(this, item)
        Toast.makeText(this, if (added) "★ nos Favoritos" else "saiu dos Favoritos", Toast.LENGTH_SHORT).show()
        if (currentCatName == "★ Favoritos") {
            allItems = FavoritesStore.load(this, kind)
            applyFilter()
        }
    }

    private fun play(url: String, title: String, streamId: String = "", posMs: Long = 0L) {
        val i = Intent(this, PlayerActivity::class.java)
        i.putExtra("url", url)
        i.putExtra("title", title)
        if (streamId.isNotBlank()) i.putExtra("stream_id", streamId)
        if (posMs > 0) i.putExtra("pos", posMs)
        startActivity(i)
    }

    // ---- adapters ----

    private class CategoryAdapter(private val onClick: (Category) -> Unit) :
        RecyclerView.Adapter<CategoryAdapter.VH>() {
        private var data: List<Category> = emptyList()
        private var selectedId: String = ""

        fun submit(list: List<Category>) {
            data = list
            selectedId = list.firstOrNull()?.id ?: ""
            notifyDataSetChanged()
        }

        fun select(id: String) {
            if (selectedId == id) return
            selectedId = id
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val v = LayoutInflater.from(parent.context).inflate(R.layout.item_category, parent, false)
            return VH(v)
        }

        override fun getItemCount(): Int = data.size

        override fun onBindViewHolder(h: VH, pos: Int) {
            val c = data[pos]
            val tv = h.itemView as TextView
            tv.text = c.name
            val selected = c.id == selectedId
            tv.setBackgroundResource(R.drawable.card_bg)
            tv.setTextColor(tv.resources.getColor(if (selected) R.color.accent else R.color.txt))
            tv.setOnClickListener { onClick(c) }
        }

        class VH(v: View) : RecyclerView.ViewHolder(v)
    }

    private class ItemAdapter(
        private val onClick: (Item) -> Unit,
        private val onLong: (Item) -> Unit = {}
    ) :
        RecyclerView.Adapter<ItemAdapter.VH>() {
        private var data: List<Item> = emptyList()

        fun submit(list: List<Item>) {
            data = list
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val v = LayoutInflater.from(parent.context).inflate(R.layout.item_card, parent, false)
            return VH(v)
        }

        override fun getItemCount(): Int = data.size

        override fun onBindViewHolder(h: VH, pos: Int) {
            val item = data[pos]
            h.title.text = item.name
            h.sub.text = item.sub
            ImageLoader.load(h.poster, item.icon)
            h.itemView.setOnClickListener { onClick(item) }
            h.itemView.setOnLongClickListener { onLong(item); true }
            h.itemView.setOnFocusChangeListener { v, focused ->
                v.animate().scaleX(if (focused) 1.06f else 1f)
                    .scaleY(if (focused) 1.06f else 1f)
                    .setDuration(120).start()
            }
        }

        inner class VH(v: View) : RecyclerView.ViewHolder(v) {
            val poster: ImageView = v.findViewById(R.id.cardPoster)
            val title: TextView = v.findViewById(R.id.cardTitle)
            val sub: TextView = v.findViewById(R.id.cardSub)
        }
    }
}
