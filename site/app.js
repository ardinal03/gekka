(() => {
  'use strict';

  // Mobile navigation hamburger toggle
  const menuToggle = document.getElementById('menu-toggle');
  const navLinks = document.getElementById('nav-links');
  const siteHeader = document.querySelector('.site-header');

  if (menuToggle && navLinks) {
    const closeMenu = () => {
      navLinks.classList.remove('open');
      menuToggle.setAttribute('aria-expanded', 'false');
    };

    menuToggle.addEventListener('click', () => {
      const expanded = navLinks.classList.toggle('open');
      menuToggle.setAttribute('aria-expanded', expanded ? 'true' : 'false');
    });

    navLinks.querySelectorAll('a').forEach((link) => {
      link.addEventListener('click', closeMenu);
    });

    document.addEventListener('click', (event) => {
      if (navLinks.classList.contains('open') && siteHeader && !siteHeader.contains(event.target)) {
        closeMenu();
      }
    });

    document.addEventListener('keydown', (event) => {
      if (event.key === 'Escape' && navLinks.classList.contains('open')) {
        closeMenu();
        menuToggle.focus();
      }
    });

    const desktopMedia = window.matchMedia('(min-width: 721px)');
    const handleMediaChange = (event) => {
      if (event.matches) closeMenu();
    };
    if (desktopMedia.addEventListener) {
      desktopMedia.addEventListener('change', handleMediaChange);
    }
  }

  const prefersReducedMotion = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
  const hasFinePointer = window.matchMedia('(hover: hover) and (pointer: fine)').matches;

  // Soft cursor-following ambient spotlight
  const ambientCursor = document.getElementById('ambient-cursor');
  if (ambientCursor && !prefersReducedMotion && hasFinePointer) {
    let tx = 0, ty = 0, cx = 0, cy = 0, init = false, raf = null;
    const tick = () => {
      cx += (tx - cx) * 0.08;
      cy += (ty - cy) * 0.08;
      ambientCursor.style.setProperty('--cursor-x', `${cx.toFixed(1)}px`);
      ambientCursor.style.setProperty('--cursor-y', `${cy.toFixed(1)}px`);
      if (Math.abs(tx - cx) < 0.4 && Math.abs(ty - cy) < 0.4) { raf = null; return; }
      raf = window.requestAnimationFrame(tick);
    };
    window.addEventListener('pointermove', (e) => {
      tx = e.clientX; ty = e.clientY;
      if (!init) { cx = tx; cy = ty; init = true; }
      ambientCursor.classList.add('is-visible');
      if (raf === null) raf = window.requestAnimationFrame(tick);
    });
    const hide = () => ambientCursor.classList.remove('is-visible');
    document.documentElement.addEventListener('pointerleave', hide);
    window.addEventListener('blur', hide);
  }

  // Auto-rotating headline label ("film" <-> "digicam")
  const rotator = document.getElementById('device-rotator');
  if (rotator && !prefersReducedMotion) {
    const items = Array.from(rotator.querySelectorAll('.rotator-item'));
    if (items.length >= 2) {
      let activeIndex = 0;
      let timer = null;
      const step = () => {
        const prev = items[activeIndex];
        const nextIndex = (activeIndex + 1) % items.length;
        const next = items[nextIndex];
        next.classList.remove('is-exiting');
        prev.classList.remove('is-active');
        prev.classList.add('is-exiting');
        prev.setAttribute('aria-hidden', 'true');
        next.classList.add('is-active');
        next.removeAttribute('aria-hidden');
        activeIndex = nextIndex;
        window.setTimeout(() => {
          prev.classList.add('no-transition');
          prev.classList.remove('is-exiting');
          void prev.offsetWidth;
          prev.classList.remove('no-transition');
        }, 560);
      };
      timer = window.setInterval(step, 3000);
      document.addEventListener('visibilitychange', () => {
        if (document.hidden) { window.clearInterval(timer); timer = null; }
        else if (!timer) { timer = window.setInterval(step, 3000); }
      });
    }
  }

  // Subtle 3D tilt on Hero lens stage
  const heroStage = document.getElementById('hero-stage');
  if (heroStage && !prefersReducedMotion && hasFinePointer) {
    heroStage.addEventListener('pointermove', (e) => {
      const r = heroStage.getBoundingClientRect();
      if (!r.width || !r.height) return;
      const nx = (e.clientX - r.left) / r.width - 0.5;
      const ny = (e.clientY - r.top) / r.height - 0.5;
      heroStage.style.setProperty('--tilt-x', `${(-ny * 6).toFixed(2)}deg`);
      heroStage.style.setProperty('--tilt-y', `${(nx * 6).toFixed(2)}deg`);
    });
    heroStage.addEventListener('pointerleave', () => {
      heroStage.style.setProperty('--tilt-x', '0deg');
      heroStage.style.setProperty('--tilt-y', '0deg');
    });
  }

  // 17 Bundled 3D LUT Presets Catalog
  const PRESETS = [
    { name: 'Gold 200', cat: 'analog', catLabel: 'Analog', pick: true, hint: 'Warm golden highlights made for sunset light and natural portraits.', fx: 'Soft Grain', colors: ['#5C3B1E', '#C88A3B', '#F2C97D'] },
    { name: 'Cine 800T', cat: 'analog', catLabel: 'Analog', pick: true, hint: 'Tungsten night cinema stock with red-orange optical halation.', fx: 'Soft Grain · Red Halation', colors: ['#0E2638', '#245A6E', '#D95338'] },
    { name: 'Cyber 2004', cat: 'ccd', catLabel: '2000s', pick: true, hint: 'Early-2000s CCD pocket digicam color with retro date stamp.', fx: 'Soft Grain · Quartz Date', colors: ['#283E58', '#6892B8', '#E0D5C2'] },
    { name: 'Cinema 2383', cat: 'modern', catLabel: 'Modern', pick: true, hint: 'Theatrical 2383 print curve with clean, protected skin tones.', fx: 'Soft Grain', colors: ['#15333E', '#3F6C74', '#D69C68'] },
    { name: 'Docu Neutral', cat: 'modern', catLabel: 'Modern', pick: true, hint: 'Honest editorial color for everyday travel, cafes, and food.', fx: 'Clean Optics', colors: ['#2E3035', '#6E737D', '#C5C7CC'] },
    { name: 'Superia 400', cat: 'analog', catLabel: 'Analog', pick: false, hint: 'Crisp emerald shadows for overcast streets and rainy afternoons.', fx: 'Soft Grain', colors: ['#223836', '#4E7B6D', '#C2B89A'] },
    { name: 'Koda 64', cat: 'analog', catLabel: 'Analog', pick: false, hint: 'Rich classic slide color built for bright sunlight and architecture.', fx: 'Clean Optics', colors: ['#4A261B', '#A84A28', '#D9A75A'] },
    { name: 'Velvia 50', cat: 'analog', catLabel: 'Analog', pick: false, hint: 'Vivid saturation and deep greens for landscapes and open skies.', fx: 'Clean Optics', colors: ['#184A5E', '#388A65', '#E69938'] },
    { name: 'HP5 400 (B&W)', cat: 'analog', catLabel: 'Analog', pick: false, hint: 'Soft classic monochrome for candid street moments and portraits.', fx: 'Soft Grain · Monochrome', colors: ['#262628', '#78787D', '#C8C8CE'] },
    { name: 'Tri-X 400 (B&W)', cat: 'analog', catLabel: 'Analog', pick: false, hint: 'Punchy high-contrast black and white for bold shadow play.', fx: 'Coarse Grain · Monochrome', colors: ['#0B0B0D', '#4B4B50', '#EAEAEF'] },
    { name: 'FinePix Chrome', cat: 'ccd', catLabel: '2000s', pick: false, hint: 'Bright retro digicam pop for colorful facades and sunny outings.', fx: 'Quartz Date', colors: ['#2E4D4A', '#D67B42', '#F0C66B'] },
    { name: 'DV Cam 2001', cat: 'ccd', catLabel: '2000s', pick: false, hint: 'Nostalgic camcorder grain, dreamy highlight bloom, and quartz date.', fx: 'Coarse Grain · Glow · Date', colors: ['#313A32', '#757E65', '#C4A573'] },
    { name: 'DSLR Classic', cat: 'ccd', catLabel: '2000s', pick: false, hint: 'Natural mid-2000s full-frame skin tones for daytime portraits.', fx: 'Clean Optics', colors: ['#3C3028', '#9A745B', '#DFC4A8'] },
    { name: 'Party Flash', cat: 'ccd', catLabel: '2000s', pick: false, hint: 'Direct night point-and-shoot flash look with warm highlight bloom.', fx: 'Soft Grain · Glow · Date', colors: ['#1E1B2E', '#8C4B68', '#F2C88B'] },
    { name: 'Editorial Matte', cat: 'modern', catLabel: 'Modern', pick: false, hint: 'Soft magazine matte with Pro-Mist highlight bloom for interiors.', fx: 'Pro-Mist Glow', colors: ['#4A3E36', '#9E8875', '#DFCFC0'] },
    { name: 'Neon Night', cat: 'modern', catLabel: 'Modern', pick: false, hint: 'Cool indigo-violet mist tuned for rain-slick night cityscapes.', fx: 'Neon Mist Glow', colors: ['#121A3B', '#4B398C', '#C956A6'] },
    { name: 'Leica Mono (B&W)', cat: 'modern', catLabel: 'Modern', pick: false, hint: 'Clean architectural monochrome with crisp tonal separation.', fx: 'Monochrome', colors: ['#09090A', '#5E5E63', '#F2F2F5'] },
  ];

  const presetGrid = document.getElementById('preset-grid');
  const presetTabs = Array.from(document.querySelectorAll('.preset-tab'));
  const moreWrap = document.getElementById('preset-more-wrap');
  const moreBtn = document.getElementById('preset-more-btn');
  const moreLabel = document.getElementById('preset-more-label');
  const mobileMedia = window.matchMedia('(max-width: 720px)');

  const CUSTOM_LUT_CARD = `
    <article class="preset-card preset-card--custom">
      <div class="preset-swatch" style="background: linear-gradient(90deg, #b87324, #f6c453, #e8845c);"></div>
      <div class="preset-head">
        <h3 class="preset-name">Custom .cube LUT</h3>
        <span class="preset-cat">Advanced</span>
      </div>
      <p class="preset-hint">Import your own 3D .cube LUT and save personal film recipes inside Settings.</p>
      <p class="preset-fx">User LUT · 100% Offline</p>
    </article>`;

  let activeFilter = 'picks';
  let isExpanded = false;

  const getInitialLimit = () => (mobileMedia.matches ? 3 : 6);

  const renderPresets = () => {
    if (!presetGrid) return;
    const list = PRESETS.filter((p) => {
      if (activeFilter === 'picks') return p.pick;
      if (activeFilter === 'all') return true;
      return p.cat === activeFilter;
    });
    const showCustom = activeFilter === 'picks' || activeFilter === 'all';
    const allCards = list.map(
      (p) => `
        <article class="preset-card">
          <div class="preset-swatch" style="background: linear-gradient(90deg, ${p.colors[0]}, ${p.colors[1]}, ${p.colors[2]});"></div>
          <div class="preset-head">
            <h3 class="preset-name">${p.name}</h3>
            <span class="preset-cat">${p.catLabel}</span>
          </div>
          <p class="preset-hint">${p.hint}</p>
          <p class="preset-fx">${p.fx}</p>
        </article>`
    );
    if (showCustom) allCards.push(CUSTOM_LUT_CARD);

    const limit = getInitialLimit();
    const hasMore = allCards.length > limit;
    const visibleCards = isExpanded || !hasMore ? allCards : allCards.slice(0, limit);
    presetGrid.innerHTML = visibleCards.join('');

    if (moreWrap && moreBtn && moreLabel) {
      moreWrap.hidden = !hasMore;
      if (hasMore) {
        const hiddenCount = allCards.length - limit;
        moreBtn.setAttribute('aria-expanded', isExpanded ? 'true' : 'false');
        moreLabel.textContent = isExpanded ? 'Show less' : `See more (${hiddenCount})`;
      }
    }
  };

  presetTabs.forEach((tab) => {
    tab.addEventListener('click', () => {
      activeFilter = tab.dataset.filter || 'picks';
      isExpanded = false;
      presetTabs.forEach((t) => {
        const active = t === tab;
        t.classList.toggle('is-active', active);
        t.setAttribute('aria-selected', active ? 'true' : 'false');
      });
      renderPresets();
    });
  });

  if (moreBtn) {
    moreBtn.addEventListener('click', () => {
      isExpanded = !isExpanded;
      renderPresets();
    });
  }

  if (mobileMedia.addEventListener) {
    mobileMedia.addEventListener('change', () => {
      isExpanded = false;
      renderPresets();
    });
  }

  renderPresets();

  // Interactive 3-Node Optical Workflow
  const STAGE_NODES = {
    photo: {
      kicker: 'PHOTO MODE',
      title: 'Fast point-and-shoot framing without over-sharpened phone artifacts',
      desc: 'Tap to meter, long-press to lock focus, and swipe along a haptic zoom rail probed directly from your phone\'s lenses. Hardware edge sharpening stays off so film grain and optical glow stay natural.',
      points: [
        'Adaptive 0.6x–10x lens rail with five classic aspect ratios',
        'Optical horizon waterpass, backlit face metering, and selfie screen flash',
        'Opt-in clean Originals backup saved neatly in DCIM/Gekka',
      ],
    },
    video: {
      kicker: '4K 60FPS LIVE-LUT VIDEO',
      title: 'Record graded 4K video in real time with zero post-render wait',
      desc: 'Every frame renders through the exact same GLSL 3D LUT shader straight into hardware MP4 encoding—with fused OIS and EIS preview stabilization, pause and resume, and live preset switching.',
      points: [
        'Real-time 4K 60fps MP4 encoding probed from hardware MediaCodecList',
        '1-tap torch, countdown timer, mic toggle, and flip lens while paused',
        'Grab 4K Live-LUT snapshots mid-recording without stopping the clip',
      ],
    },
    studio: {
      kicker: 'RE-PRESET STUDIO',
      title: 'Re-grade photos or trim video clips right inside the built-in gallery',
      desc: 'Open your DCIM/Gekka shots, compare before and after with a 120Hz split-wipe, try a different film stock, straighten without black corners, or trim and mute clips losslessly.',
      points: [
        'Non-destructive Photo Editor with 30-step Undo/Redo and 4 frames',
        'Lossless Video Trim and Mute in under 0.5 seconds',
        'Android System Photo Picker and Share support with zero gallery scans',
      ],
    },
  };

  const nodeBtns = Array.from(document.querySelectorAll('[data-stage-node]'));
  const dKicker = document.getElementById('stage-detail-kicker');
  const dTitle = document.getElementById('stage-detail-title');
  const dDesc = document.getElementById('stage-detail-desc');
  const dList = document.getElementById('stage-detail-highlights');

  nodeBtns.forEach((btn) => {
    btn.addEventListener('click', () => {
      const data = STAGE_NODES[btn.dataset.stageNode];
      if (!data) return;
      nodeBtns.forEach((b) => {
        const active = b === btn;
        b.classList.toggle('is-selected', active);
        b.setAttribute('aria-selected', active ? 'true' : 'false');
      });
      if (dKicker) dKicker.textContent = data.kicker;
      if (dTitle) dTitle.textContent = data.title;
      if (dDesc) dDesc.textContent = data.desc;
      if (dList) {
        dList.innerHTML = data.points.map((p) => `<li>${p}</li>`).join('');
      }
    });
  });

  // Floating Dock Visibility
  const heroSection = document.querySelector('.hero');
  const footerSection = document.getElementById('site-footer');
  const floatingDock = document.getElementById('floating-dock');

  if (floatingDock && 'IntersectionObserver' in window && (heroSection || footerSection)) {
    let heroVisible = Boolean(heroSection);
    let footerVisible = false;

    const syncDock = () => {
      const visible = !heroVisible && !footerVisible;
      floatingDock.classList.toggle('is-visible', visible);
      floatingDock.setAttribute('aria-hidden', visible ? 'false' : 'true');
      floatingDock.inert = !visible;
    };

    const dockObserver = new IntersectionObserver(
      (entries) => {
        entries.forEach((entry) => {
          if (entry.target === heroSection) heroVisible = entry.isIntersecting;
          else if (entry.target === footerSection) footerVisible = entry.isIntersecting;
        });
        syncDock();
      },
      { threshold: 0.08 }
    );

    if (heroSection) dockObserver.observe(heroSection);
    if (footerSection) dockObserver.observe(footerSection);
  }

  // Navbar Scroll-Spy
  if (navLinks && 'IntersectionObserver' in window) {
    const sections = Array.from(document.querySelectorAll('main section[id]'));
    const navAnchors = Array.from(navLinks.querySelectorAll('a[href^="#"]'));

    if (sections.length && navAnchors.length) {
      const spy = new IntersectionObserver(
        (entries) => {
          entries.forEach((entry) => {
            if (!entry.isIntersecting) return;
            const id = `#${entry.target.id}`;
            navAnchors.forEach((a) => a.classList.toggle('active', a.getAttribute('href') === id));
          });
        },
        { rootMargin: '-35% 0px -55% 0px' }
      );
      sections.forEach((s) => spy.observe(s));
    }
  }

  // Gradual Scroll Fade Reveal & Bottom Viewport Fade (Exact AEXDeck smoothstep + atBottom)
  const revealEls = Array.from(document.querySelectorAll('[data-reveal]'));
  const bottomFade = document.getElementById('viewport-bottom-fade');

  if (revealEls.length && !prefersReducedMotion) {
    document.documentElement.classList.add('js-reveal');
  }

  if (revealEls.length || bottomFade) {
    let scrollRaf = null;

    const updateScrollFade = () => {
      scrollRaf = null;
      const vh = window.innerHeight || 800;
      const docHeight = document.documentElement.scrollHeight;
      const atBottom = window.scrollY + vh >= docHeight - 24;
      const canScroll = docHeight > vh + 32;

      if (bottomFade) {
        bottomFade.classList.toggle('is-hidden', !canScroll || atBottom);
      }

      if (!prefersReducedMotion && revealEls.length) {
        const startY = vh * 0.98;
        const endY = vh * 0.64;
        const span = Math.max(1, startY - endY);

        revealEls.forEach((el) => {
          if (atBottom) {
            el.style.setProperty('--reveal', '1');
            return;
          }
          const rect = el.getBoundingClientRect();
          const raw = Math.max(0, Math.min(1, (startY - rect.top) / span));
          const eased = raw * raw * (3 - 2 * raw);
          el.style.setProperty('--reveal', eased.toFixed(3));
        });
      }
    };

    const onScroll = () => {
      if (scrollRaf === null) scrollRaf = window.requestAnimationFrame(updateScrollFade);
    };

    updateScrollFade();
    window.addEventListener('scroll', onScroll, { passive: true });
    window.addEventListener('resize', onScroll, { passive: true });
  }
})();
