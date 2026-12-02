package com.pocket.sdk.tts;

import com.pocket.app.App;
import com.pocket.app.AppThreads;
import com.pocket.local.db.AppDatabase;
import com.pocket.local.db.ArticleEntity;
import com.pocket.sdk.Pocket;
import com.pocket.sdk.api.generated.enums.ItemStatus;
import com.pocket.sdk.api.generated.thing.Item;
import com.pocket.sdk.api.thing.ItemUtil;
import com.pocket.sdk.api.value.Timestamp;
import com.pocket.sdk.api.value.UrlString;
import com.pocket.sync.source.subscribe.Subscription;

import java.util.ArrayList;
import java.util.List;

public class UnreadArticlesList implements Playlist {

	private static final int COUNT = 50;

	private final List<Subscription> subscriptions = new ArrayList<>();

	private final Pocket pocket;
	private final AppThreads threads;
	private final int minWordCount;
	private final int maxWordCount;

	private List<Track> list;
	private Listener listener;

	UnreadArticlesList(Pocket pocket, AppThreads threads, int minWordCount, int maxWordCount) {
		this.pocket = pocket;
		this.threads = threads;
		this.minWordCount = minWordCount;
		this.maxWordCount = maxWordCount;
	}

	@Override
	public boolean isLoaded() {
		return list != null;
	}

	@Override
	public void load(OnLoad onLoaded) {
		if (isLoaded()) {
			onLoaded.onPlaylistLoaded(this);
			return;
		}

		threads.async(() -> {
			List<Track> loaded = new ArrayList<>();
			try {
				List<ArticleEntity> articles = AppDatabase.getInstance(App.getApp())
					.articleDao()
					.getAllSync();
				for (ArticleEntity a : articles) {
					
					String plain = a.getPlainText() != null ? a.getPlainText().trim() : "";
					int words = plain.isEmpty() ? 0 : plain.split("\\s+").length;
					Item item = pocket.spec().things().item()
						.item_id(String.valueOf(a.getId()))
						.given_url(new UrlString(a.getUrl()))
						.resolved_url(new UrlString(a.getUrl()))
						.title(a.getDisplayTitle())
						.excerpt(a.getExcerpt())
						.status(ItemStatus.UNREAD)
						.favorite(a.isFavorite())
						.is_article(true)
						.word_count(words)
						.time_added(new Timestamp(a.getSavedAt() / 1000L))
						.build();
					loaded.add(TrackKt.toTrack(item));
					if (loaded.size() >= COUNT) break;
				}
			} catch (Throwable ignored) {
			}

			threads.runOrPostOnUiThread(() -> {
				list = new ArrayList<>();
				for (Track t : loaded) {
					insert(t);
				}
				onLoaded.onPlaylistLoaded(UnreadArticlesList.this);
			});
		});
	}

	@Override
	public Track get(int i) {
		if (list == null || i < 0 || i >= list.size()) {
			return null;
		}
		return list.get(i);
	}

	@Override
	public int size() {
		return list != null ? list.size() : 0;
	}

	@Override
	public void clear() {
		list = null;
		ArrayList<Subscription> subs = new ArrayList<>(subscriptions);
		subscriptions.clear();
		threads.async(() -> {
			for (Subscription s : subs) {
				s.stop();
			}
		});
	}

	@Override
	public int indexOf(String url) {
		return indexOf(TrackKt.toTrack(ItemUtil.create(url, pocket.spec())));
	}

	@Override
	public int indexOf(Track e) {
		if (list == null || e == null) return -1;
		for (int i = 0; i < list.size(); i++) {
			if (list.get(i).idUrl.equals(e.idUrl)) return i;
		}
		return list.indexOf(e);
	}

	@Override
	public void insert(int index, Track e) {
		if (list == null) {
			list = new ArrayList<>();
		}
		if (index >= size()) {
			list.add(e);
		} else {
			list.add(index, e);
		}
	}

	private void insert(Track t) {
		insert(size(), t);
	}

	@Override
	public void remove(Track track) {
		if (list != null) list.remove(track);
	}

	@Override
	public Track before(Track current) {
		int index = indexOf(current);
		if (index <= 0 || size() == 0) {
			return null;
		} else {
			return get(index - 1);
		}
	}

	@Override
	public Track after(Track current) {
		int index = indexOf(current);
		if (index >= size() - 1) {
			return null;
		} else {
			return get(index + 1);
		}
	}

	@Override
	public List<Track> get() {
		return list != null ? new ArrayList<>(list) : new ArrayList<>();
	}

	@Override
	public void setListener(Listener listener) {
		this.listener = listener;
	}
}
