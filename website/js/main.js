// The Unseen (Area 1051) — Persistent Soundtrack Player, SPA Navigation,
// Accessible Lightbox (<dialog closedby="any"> + fallback) & Specimen Registry

(() => {
  const TRACKS = [
    {
      title: 'Blackwater Relay',
      mood: 'Containment Corridor Pulse • xCONFLiCTiONx',
      duration: '3:09',
      src: '/assets/audio/01_blackwater_relay.mp3',
    },
    {
      title: 'Cold Aperture',
      mood: 'Sterile Observation Ambience • xCONFLiCTiONx',
      duration: '3:05',
      src: '/assets/audio/02_cold_aperture.mp3',
    },
    {
      title: 'Dead Frequency',
      mood: 'Radio Static & Stealth Tension • xCONFLiCTiONx',
      duration: '2:25',
      src: '/assets/audio/03_dead_frequency.mp3',
    },
    {
      title: 'Ghost Carrier',
      mood: 'Neural Link Sub-Harmonics • xCONFLiCTiONx',
      duration: '3:07',
      src: '/assets/audio/04_ghost_carrier.mp3',
    },
    {
      title: 'Subsurface Protocol',
      mood: 'Deep Facility Hum • xCONFLiCTiONx',
      duration: '2:24',
      src: '/assets/audio/05_subsurface_protocol.mp3',
    },
    {
      title: 'Zero Meridian',
      mood: 'Storm Perimeter Escape • xCONFLiCTiONx',
      duration: '3:07',
      src: '/assets/audio/06_zero_meridian.mp3',
    },
  ];

  const CHAPTER_LABELS = {
    1: 'Ch 1 · Area 1051',
    2: 'Ch 2 · Foundry',
    3: 'Ch 3 · Surface Relay',
    4: 'Ch 4 · Bio-Archive',
    5: 'Ch 5 · Sector Zero',
  };

  const supportsAccentColor = typeof CSS !== 'undefined' && CSS.supports && CSS.supports('accent-color', '#0078D4');
  const reducedMotion = window.matchMedia('(prefers-reduced-motion: reduce)');

  const fmtTime = (sec) => {
    if (!Number.isFinite(sec) || sec < 0) return '0:00';
    const m = Math.floor(sec / 60);
    const s = Math.floor(sec % 60);
    return `${m}:${s.toString().padStart(2, '0')}`;
  };

  function syncSliderProgress(el) {
    if (!el || supportsAccentColor) return;
    const min = Number(el.min || 0);
    const max = Number(el.max || 100);
    const pct = max > min ? ((Number(el.value) - min) / (max - min)) * 100 : 0;
    el.style.setProperty('--progress', `${pct}%`);
  }

  let currentIdx = 0;
  let isPlaying = false;
  let trackLoaded = false;
  let audio = null;
  let audioCtx = null;
  let analyser = null;
  let dataArray = null;
  let visualizerRafId = null;

  let topPlayBtn, topPlayIcon, topTitle, topCurTime, topDur, topSeek, topVol;
  let homeDeck = null;
  let specimensCache = null;

  function ensureAudio() {
    if (audio) return audio;
    audio = document.createElement('audio');
    audio.id = 'ostGlobalAudio';
    audio.preload = 'none';
    audio.volume = 0.72;
    audio.style.display = 'none';
    document.body.appendChild(audio);

    audio.addEventListener('ended', () => {
      loadTrack(currentIdx + 1, true);
    });

    audio.addEventListener('loadedmetadata', () => {
      if (Number.isFinite(audio.duration)) {
        const d = fmtTime(audio.duration);
        if (topDur) topDur.textContent = d;
        if (homeDeck?.durEl) homeDeck.durEl.textContent = d;
      }
    });

    audio.addEventListener('timeupdate', () => {
      if (!Number.isFinite(audio.duration) || audio.duration <= 0) return;
      const cur = fmtTime(audio.currentTime);
      const val = String(Math.round((audio.currentTime / audio.duration) * 1000));
      if (topCurTime) topCurTime.textContent = cur;
      if (topSeek) {
        topSeek.value = val;
        syncSliderProgress(topSeek);
      }
      if (homeDeck?.curTimeEl) homeDeck.curTimeEl.textContent = cur;
      if (homeDeck?.seekEl) {
        homeDeck.seekEl.value = val;
        syncSliderProgress(homeDeck.seekEl);
      }
    });

    return audio;
  }

  function initWebAudio() {
    if (audioCtx || !audio) return;
    try {
      const AudioContextCtor = window.AudioContext || window.webkitAudioContext;
      audioCtx = new AudioContextCtor();
      const source = audioCtx.createMediaElementSource(audio);
      analyser = audioCtx.createAnalyser();
      analyser.fftSize = 128;
      analyser.smoothingTimeConstant = 0.84;
      source.connect(analyser);
      analyser.connect(audioCtx.destination);
      dataArray = new Uint8Array(analyser.frequencyBinCount);
    } catch {
      audioCtx = null;
      analyser = null;
    }
  }

  async function playCurrentAudio() {
    ensureAudio();
    if (!trackLoaded) {
      audio.src = TRACKS[currentIdx].src;
      trackLoaded = true;
    }
    initWebAudio();
    if (audioCtx && audioCtx.state === 'suspended') {
      try { await audioCtx.resume(); } catch { /* ignore */ }
    }
    try {
      await audio.play();
      isPlaying = true;
      syncAllUI();
    } catch {
      isPlaying = false;
      syncAllUI();
    }
  }

  function togglePlayPause() {
    ensureAudio();
    if (!trackLoaded || audio.paused) {
      playCurrentAudio();
    } else {
      audio.pause();
      isPlaying = false;
      syncAllUI();
    }
  }

  function loadTrack(idx, autoPlay) {
    ensureAudio();
    currentIdx = (idx + TRACKS.length) % TRACKS.length;
    if (autoPlay) {
      audio.src = TRACKS[currentIdx].src;
      trackLoaded = true;
      audio.load();
    } else {
      trackLoaded = false;
    }
    if (topSeek) { topSeek.value = '0'; syncSliderProgress(topSeek); }
    if (topCurTime) topCurTime.textContent = '0:00';
    if (topDur) topDur.textContent = TRACKS[currentIdx].duration;
    if (homeDeck) {
      if (homeDeck.seekEl) { homeDeck.seekEl.value = '0'; syncSliderProgress(homeDeck.seekEl); }
      if (homeDeck.curTimeEl) homeDeck.curTimeEl.textContent = '0:00';
      if (homeDeck.durEl) homeDeck.durEl.textContent = TRACKS[currentIdx].duration;
    }
    if (autoPlay) {
      playCurrentAudio();
    } else {
      isPlaying = false;
      syncAllUI();
    }
  }

  function setVolume(vol01) {
    ensureAudio();
    const clamped = Math.max(0, Math.min(1, vol01));
    audio.volume = clamped;
    const pct = String(Math.round(clamped * 100));
    if (topVol && topVol.value !== pct) topVol.value = pct;
    if (homeDeck?.volEl && homeDeck.volEl.value !== pct) homeDeck.volEl.value = pct;
    syncSliderProgress(topVol);
    syncSliderProgress(homeDeck?.volEl);
  }

  function seekToRatio(ratio) {
    if (!audio || !trackLoaded || !Number.isFinite(audio.duration) || audio.duration <= 0) return;
    audio.currentTime = Math.max(0, Math.min(1, ratio)) * audio.duration;
  }

  function syncAllUI() {
    const tr = TRACKS[currentIdx];
    const icon = isPlaying ? '\u275A\u275A' : '\u25B6';

    if (topTitle) topTitle.textContent = tr.title;
    if (topPlayIcon) topPlayIcon.textContent = icon;
    if (topPlayBtn) topPlayBtn.setAttribute('aria-label', isPlaying ? 'Pause soundtrack' : 'Play soundtrack');

    if (homeDeck) {
      if (homeDeck.nowTitle) homeDeck.nowTitle.textContent = tr.title;
      if (homeDeck.nowMeta) homeDeck.nowMeta.textContent = `${tr.mood} \u2022 Track ${currentIdx + 1} of ${TRACKS.length}`;
      if (homeDeck.playIcon) homeDeck.playIcon.textContent = icon;
      if (homeDeck.playText) homeDeck.playText.textContent = isPlaying ? 'Pause' : 'Play Soundtrack';
      if (homeDeck.playBtn) homeDeck.playBtn.setAttribute('aria-label', isPlaying ? 'Pause soundtrack' : 'Play soundtrack');
      renderHomePlaylist();
    }
  }

  function mountTopBar() {
    const header = document.querySelector('.site-header');
    if (!header || header.querySelector('.ost-topbar')) return;

    const bar = document.createElement('div');
    bar.className = 'ost-topbar';
    bar.setAttribute('role', 'region');
    bar.setAttribute('aria-label', 'The Unseen Soundtrack Player');

    bar.innerHTML = `
      <div class="ost-topbar-inner">
        <div class="ost-top-controls">
          <button id="ostTopPrev" class="ost-top-btn" type="button" aria-label="Previous track" title="Previous track">&#9198;</button>
          <button id="ostTopPlay" class="ost-top-btn ost-top-btn-play" type="button" aria-label="Play soundtrack" title="Play / Pause"><span id="ostTopPlayIcon">&#9654;</span></button>
          <button id="ostTopNext" class="ost-top-btn" type="button" aria-label="Next track" title="Next track">&#9197;</button>
        </div>
        <div class="ost-top-info">
          <span class="ost-top-note" aria-hidden="true">&#9835;</span>
          <span id="ostTopTitle" class="ost-top-title"></span>
        </div>
        <div class="ost-top-progress">
          <span id="ostTopCurTime" class="ost-top-time">0:00</span>
          <input id="ostTopSeek" class="ost-top-seek" type="range" min="0" max="1000" value="0" aria-label="Seek soundtrack">
          <span id="ostTopDur" class="ost-top-time"></span>
        </div>
        <div class="ost-top-vol-wrap">
          <span class="ost-top-time" aria-hidden="true">&#128266;</span>
          <input id="ostTopVol" class="ost-top-vol" type="range" min="0" max="100" value="72" aria-label="Soundtrack volume">
        </div>
      </div>
    `;
    header.insertBefore(bar, header.firstChild);

    topPlayBtn = bar.querySelector('#ostTopPlay');
    topPlayIcon = bar.querySelector('#ostTopPlayIcon');
    topTitle = bar.querySelector('#ostTopTitle');
    topCurTime = bar.querySelector('#ostTopCurTime');
    topDur = bar.querySelector('#ostTopDur');
    topSeek = bar.querySelector('#ostTopSeek');
    topVol = bar.querySelector('#ostTopVol');

    topTitle.textContent = TRACKS[0].title;
    topDur.textContent = TRACKS[0].duration;
    syncSliderProgress(topSeek);
    syncSliderProgress(topVol);

    bar.querySelector('#ostTopPrev').addEventListener('click', () => loadTrack(currentIdx - 1, true));
    bar.querySelector('#ostTopNext').addEventListener('click', () => loadTrack(currentIdx + 1, true));
    topPlayBtn.addEventListener('click', togglePlayPause);
    topSeek.addEventListener('input', () => {
      syncSliderProgress(topSeek);
      seekToRatio(Number(topSeek.value) / 1000);
    });
    topVol.addEventListener('input', () => setVolume(Number(topVol.value) / 100));
  }

  function renderHomePlaylist() {
    if (!homeDeck?.playlistEl) return;
    homeDeck.playlistEl.textContent = '';
    TRACKS.forEach((tr, idx) => {
      const btn = document.createElement('button');
      btn.type = 'button';
      btn.className = 'ost-track' + (idx === currentIdx ? ' active' : '') + (idx === currentIdx && isPlaying ? ' playing' : '');
      btn.setAttribute('role', 'listitem');

      const left = document.createElement('div');
      left.className = 'ost-track-left';
      const num = document.createElement('span');
      num.className = 'ost-track-num';
      num.textContent = String(idx + 1).padStart(2, '0');
      const info = document.createElement('div');
      info.className = 'ost-track-info';
      const title = document.createElement('div');
      title.className = 'ost-track-title';
      title.textContent = tr.title;
      const mood = document.createElement('div');
      mood.className = 'ost-track-mood';
      mood.textContent = tr.mood;
      info.append(title, mood);
      left.append(num, info);

      const right = document.createElement('div');
      right.className = 'ost-track-right';
      const eq = document.createElement('span');
      eq.className = 'ost-eq';
      eq.setAttribute('aria-hidden', 'true');
      eq.append(document.createElement('span'), document.createElement('span'), document.createElement('span'));
      const dur = document.createElement('span');
      dur.className = 'ost-track-dur';
      dur.textContent = tr.duration;
      right.append(eq, dur);

      btn.append(left, right);
      btn.addEventListener('click', () => loadTrack(idx, true));
      homeDeck.playlistEl.appendChild(btn);
    });
  }

  function drawHomeVisualizer() {
    if (!homeDeck?.ctx || !homeDeck?.canvas || !document.body.contains(homeDeck.canvas)) {
      visualizerRafId = null;
      return;
    }
    const { ctx, canvas } = homeDeck;
    const w = canvas.width;
    const h = canvas.height;
    ctx.clearRect(0, 0, w, h);

    const bars = 48;
    const gap = 5;
    const barW = (w - gap * (bars - 1)) / bars;

    if (analyser && isPlaying && dataArray) {
      analyser.getByteFrequencyData(dataArray);
    }

    const t = reducedMotion.matches ? 0 : performance.now() * 0.0014;
    for (let i = 0; i < bars; i++) {
      let val = 0.09 + 0.04 * Math.sin(t + i * 0.35);
      if (analyser && isPlaying && dataArray) {
        const bin = Math.min(dataArray.length - 1, Math.floor((i / bars) * (dataArray.length * 0.72)));
        val = Math.max(0.06, dataArray[bin] / 255);
      }
      const barH = Math.max(6, val * (h * 0.78));
      const x = i * (barW + gap);
      const y = h - barH;
      const grad = ctx.createLinearGradient(0, y, 0, h);
      grad.addColorStop(0, isPlaying ? 'rgba(94, 234, 212, 0.90)' : 'rgba(94, 234, 212, 0.25)');
      grad.addColorStop(1, isPlaying ? 'rgba(0, 120, 212, 0.22)' : 'rgba(0, 120, 212, 0.06)');
      ctx.fillStyle = grad;
      ctx.beginPath();
      if (ctx.roundRect) {
        ctx.roundRect(x, y, barW, barH, [3, 3, 0, 0]);
      } else {
        ctx.rect(x, y, barW, barH);
      }
      ctx.fill();
    }

    if (!reducedMotion.matches) {
      visualizerRafId = requestAnimationFrame(drawHomeVisualizer);
    }
  }

  function bindHomeSoundtrackDeck() {
    if (visualizerRafId) {
      cancelAnimationFrame(visualizerRafId);
      visualizerRafId = null;
    }
    const deck = document.getElementById('ostDeck');
    if (!deck) {
      homeDeck = null;
      return;
    }

    const canvas = document.getElementById('ostVisualizer');
    homeDeck = {
      playlistEl: document.getElementById('ostPlaylist'),
      nowTitle: document.getElementById('ostNowTitle'),
      nowMeta: document.getElementById('ostNowMeta'),
      playBtn: document.getElementById('ostPlayPause'),
      playIcon: document.getElementById('ostPlayIcon'),
      playText: document.getElementById('ostPlayText'),
      prevBtn: document.getElementById('ostPrev'),
      nextBtn: document.getElementById('ostNext'),
      seekEl: document.getElementById('ostSeek'),
      curTimeEl: document.getElementById('ostCurrentTime'),
      durEl: document.getElementById('ostDuration'),
      volEl: document.getElementById('ostVolume'),
      canvas,
      ctx: canvas ? canvas.getContext('2d') : null,
    };

    homeDeck.playBtn?.addEventListener('click', togglePlayPause);
    homeDeck.prevBtn?.addEventListener('click', () => loadTrack(currentIdx - 1, true));
    homeDeck.nextBtn?.addEventListener('click', () => loadTrack(currentIdx + 1, true));
    homeDeck.seekEl?.addEventListener('input', () => {
      syncSliderProgress(homeDeck.seekEl);
      seekToRatio(Number(homeDeck.seekEl.value) / 1000);
    });
    if (homeDeck.volEl) {
      homeDeck.volEl.value = String(Math.round((audio?.volume ?? 0.72) * 100));
      syncSliderProgress(homeDeck.volEl);
      homeDeck.volEl.addEventListener('input', () => setVolume(Number(homeDeck.volEl.value) / 100));
    }

    if (audio && trackLoaded && Number.isFinite(audio.duration) && audio.duration > 0) {
      if (homeDeck.curTimeEl) homeDeck.curTimeEl.textContent = fmtTime(audio.currentTime);
      if (homeDeck.durEl) homeDeck.durEl.textContent = fmtTime(audio.duration);
      if (homeDeck.seekEl) {
        homeDeck.seekEl.value = String(Math.round((audio.currentTime / audio.duration) * 1000));
        syncSliderProgress(homeDeck.seekEl);
      }
    } else if (homeDeck.durEl) {
      homeDeck.durEl.textContent = TRACKS[currentIdx].duration;
    }

    syncAllUI();
    drawHomeVisualizer();
  }

  // Accessible Lightbox (<dialog closedby="any"> + Safari coordinate fallback)
  function bindLightbox() {
    const dialog = document.getElementById('lightboxDialog');
    if (!dialog) return;

    const imgEl = document.getElementById('lightboxImg');
    const titleEl = document.getElementById('lightboxTitle');
    const captionEl = document.getElementById('lightboxCaption');

    document.querySelectorAll('[data-lightbox-src]').forEach((trigger) => {
      if (trigger.dataset.lbBound) return;
      trigger.dataset.lbBound = '1';
      trigger.addEventListener('click', () => {
        imgEl.src = trigger.dataset.lightboxSrc;
        imgEl.alt = trigger.dataset.lightboxTitle || 'The Unseen Screenshot';
        titleEl.textContent = trigger.dataset.lightboxTitle || 'The Unseen';
        captionEl.textContent = trigger.dataset.lightboxCaption || '';
        dialog.showModal();
      });
    });

    if (!('closedBy' in HTMLDialogElement.prototype) && !dialog.dataset.lbBackdropBound) {
      dialog.dataset.lbBackdropBound = '1';
      dialog.addEventListener('click', (event) => {
        if (event.target !== dialog) return;
        const rect = dialog.getBoundingClientRect();
        const inside =
          rect.top <= event.clientY &&
          event.clientY <= rect.top + rect.height &&
          rect.left <= event.clientX &&
          event.clientX <= rect.left + rect.width;
        if (!inside) dialog.close();
      });
    }
  }

  // Interactive 50-Specimen Registry
  async function bindSpecimenRegistry() {
    const grid = document.getElementById('specimenGrid');
    if (!grid) return;

    const searchInput = document.getElementById('specimenSearch');
    const anomalyToggle = document.getElementById('anomalyOnly');
    const revealNotes = document.getElementById('revealNotes');
    const countEl = document.getElementById('specimenCount');
    const pills = Array.from(document.querySelectorAll('[data-chapter-filter]'));

    let activeChapter = 'all';

    if (!specimensCache) {
      try {
        const res = await fetch('/data/specimens.json');
        if (!res.ok) throw new Error('HTTP ' + res.status);
        specimensCache = await res.json();
      } catch {
        grid.textContent = 'Unable to load specimen registry data.';
        return;
      }
    }

    function render() {
      const q = (searchInput?.value || '').trim().toLowerCase();
      const onlyAnom = Boolean(anomalyToggle?.checked);
      const showNotes = revealNotes ? revealNotes.checked : true;

      const filtered = specimensCache.filter((s) => {
        if (activeChapter !== 'all' && String(s.chapter) !== activeChapter) return false;
        if (onlyAnom && !s.anomaly) return false;
        if (q) {
          const hay = `${s.code} ${s.name} ${s.classification} ${s.location} ${showNotes ? s.fieldNote : ''}`.toLowerCase();
          if (!hay.includes(q)) return false;
        }
        return true;
      });

      if (countEl) {
        countEl.textContent = `Showing ${filtered.length} of ${specimensCache.length} cataloged specimens${activeChapter === '1' ? ' (all 8 playable in Chapter 1 beta)' : ''}`;
      }

      grid.textContent = '';
      if (filtered.length === 0) {
        const empty = document.createElement('p');
        empty.style.color = 'var(--text-muted)';
        empty.textContent = 'No specimens match your current filter.';
        grid.appendChild(empty);
        return;
      }

      const frag = document.createDocumentFragment();
      for (const s of filtered) {
        const card = document.createElement('article');
        card.className = 'specimen-card';
        card.style.setProperty('--spec-accent', s.accent);

        const top = document.createElement('div');
        top.className = 'specimen-top';

        const code = document.createElement('span');
        code.className = 'specimen-code';
        code.textContent = s.code;

        const badge = document.createElement('span');
        if (s.anomaly) {
          badge.className = 'tag tag-violet';
          badge.textContent = 'Anomaly';
        } else if (s.chapter === 1) {
          badge.className = 'tag tag-bio';
          badge.textContent = 'Playable';
        } else {
          badge.className = 'tag';
          badge.textContent = CHAPTER_LABELS[s.chapter] || `Ch ${s.chapter}`;
        }
        top.append(code, badge);

        const name = document.createElement('div');
        name.className = 'specimen-name';
        name.textContent = s.name;

        const cls = document.createElement('div');
        cls.className = 'specimen-class';
        cls.textContent = s.classification;

        const loc = document.createElement('div');
        loc.className = 'specimen-loc';
        loc.textContent = s.location;

        const note = document.createElement('p');
        note.className = 'specimen-note' + (showNotes ? '' : ' note-concealed');
        note.textContent = s.fieldNote;

        card.append(top, name, cls, loc, note);
        frag.appendChild(card);
      }
      grid.appendChild(frag);
    }

    pills.forEach((btn) => {
      btn.addEventListener('click', () => {
        activeChapter = btn.dataset.chapterFilter || 'all';
        pills.forEach((p) => {
          const isActive = p === btn;
          p.classList.toggle('active', isActive);
          p.setAttribute('aria-pressed', String(isActive));
        });
        render();
      });
    });

    searchInput?.addEventListener('input', render);
    anomalyToggle?.addEventListener('change', render);
    revealNotes?.addEventListener('change', render);
    render();
  }

  function updateActiveNav(pathname) {
    const norm = pathname.endsWith('/') ? pathname : `${pathname}/`;
    document.querySelectorAll('.nav-links a[href]').forEach((a) => {
      const href = a.getAttribute('href');
      if (!href || href.startsWith('http') || href.startsWith('#')) return;
      const hrefNorm = href.endsWith('/') ? href : `${href}/`;
      const isActive = hrefNorm === norm;
      a.classList.toggle('active', isActive);
      if (isActive) {
        a.setAttribute('aria-current', 'page');
      } else {
        a.removeAttribute('aria-current');
      }
    });
  }

  async function navigateTo(urlStr, pushHistory) {
    try {
      const targetUrl = new URL(urlStr, window.location.origin);
      const res = await fetch(targetUrl.pathname + targetUrl.search, { credentials: 'same-origin' });
      if (!res.ok) {
        window.location.href = targetUrl.href;
        return;
      }
      const html = await res.text();
      const doc = new DOMParser().parseFromString(html, 'text/html');
      const newMain = doc.querySelector('main');
      const curMain = document.querySelector('main');
      if (!newMain || !curMain) {
        window.location.href = targetUrl.href;
        return;
      }

      curMain.replaceWith(newMain);
      document.title = doc.title;

      const newDialog = doc.getElementById('lightboxDialog');
      const curDialog = document.getElementById('lightboxDialog');
      if (newDialog && !curDialog) {
        document.body.appendChild(newDialog);
      } else if (!newDialog && curDialog) {
        curDialog.remove();
      }

      if (pushHistory) {
        history.pushState({ url: targetUrl.href }, '', targetUrl.href);
      }

      updateActiveNav(targetUrl.pathname);

      const navLinks = document.getElementById('navLinks');
      const menuToggle = document.getElementById('menuToggle');
      if (navLinks?.classList.contains('open')) {
        navLinks.classList.remove('open');
        menuToggle?.setAttribute('aria-expanded', 'false');
      }

      bindLightbox();
      bindHomeSoundtrackDeck();
      bindSpecimenRegistry();

      if (targetUrl.hash) {
        const targetEl = document.querySelector(targetUrl.hash);
        if (targetEl) {
          targetEl.scrollIntoView();
          return;
        }
      }
      window.scrollTo({ top: 0, behavior: 'instant' });
    } catch {
      window.location.href = urlStr;
    }
  }

  function setupSpaNavigation() {
    document.addEventListener('click', (event) => {
      if (event.defaultPrevented || event.button !== 0 || event.metaKey || event.ctrlKey || event.shiftKey || event.altKey) {
        return;
      }
      const link = event.target.closest('a[href]');
      if (!link) return;
      if (link.target && link.target !== '_self') return;
      if (link.hasAttribute('download')) return;

      const href = link.getAttribute('href');
      if (!href || href.startsWith('#') || href.startsWith('mailto:') || href.startsWith('tel:')) return;

      const targetUrl = new URL(link.href, window.location.origin);
      if (targetUrl.origin !== window.location.origin) return;

      if (targetUrl.pathname === window.location.pathname && targetUrl.hash) {
        return;
      }

      event.preventDefault();
      navigateTo(targetUrl.href, true);
    });

    window.addEventListener('popstate', () => {
      navigateTo(window.location.href, false);
    });
  }

  document.addEventListener('DOMContentLoaded', () => {
    const menuToggle = document.getElementById('menuToggle');
    const navLinks = document.getElementById('navLinks');
    if (menuToggle && navLinks) {
      menuToggle.addEventListener('click', () => {
        const expanded = navLinks.classList.toggle('open');
        menuToggle.setAttribute('aria-expanded', String(expanded));
      });
    }

    ensureAudio();
    mountTopBar();
    loadTrack(0, false);
    bindLightbox();
    bindHomeSoundtrackDeck();
    bindSpecimenRegistry();
    setupSpaNavigation();
  });
})();
