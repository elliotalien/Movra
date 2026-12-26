(() => {
  "use strict";

  const DATASETS = {
    all: {
      label: "All",
      count: 1248,
      bytesMB: 986.4,
      archive: "design-archive-all.zip",
      items: [
        { name: "IMG_20261226_0942.jpg", meta: "Photo · 4032×3024", size: "3.4 MB" },
        { name: "keynote-recap-1080p.mp4", meta: "Video · 01:42 · muted", size: "64.2 MB" },
        { name: "brand-kit-v4.pdf", meta: "Document · application/pdf", size: "18.4 MB" },
      ],
      streamNames: [
        "IMG_20261226_0942.jpg",
        "keynote-recap-1080p.mp4",
        "grid-system-spec.pdf",
        "voice-note-0042.ogg",
        "poster-final-v3.png",
        "brand-kit-v4.pdf",
      ],
    },
    photos: {
      label: "Photos",
      count: 487,
      bytesMB: 312.8,
      archive: "design-archive-photos.zip",
      items: [
        { name: "IMG_20261226_0942.jpg", meta: "Photo · 4032×3024", size: "3.4 MB" },
        { name: "oled-contrast-check.png", meta: "Photo · 1440×3120", size: "1.8 MB" },
        { name: "poster-final-v3.png", meta: "Photo · 2400×3200", size: "4.6 MB" },
      ],
      streamNames: [
        "IMG_20261226_0942.jpg",
        "oled-contrast-check.png",
        "poster-final-v3.png",
        "type-specimen-02.jpg",
        "cover-export-hd.png",
      ],
    },
    videos: {
      label: "Videos",
      count: 142,
      bytesMB: 528.0,
      archive: "design-archive-videos.zip",
      items: [
        { name: "keynote-recap-1080p.mp4", meta: "Video · 01:42 · muted", size: "64.2 MB" },
        { name: "motion-prototype.mp4", meta: "Video · 00:24 · muted", size: "14.8 MB" },
        { name: "launch-reel-draft.mp4", meta: "Video · 00:58 · muted", size: "38.5 MB" },
      ],
      streamNames: [
        "keynote-recap-1080p.mp4",
        "motion-prototype.mp4",
        "launch-reel-draft.mp4",
        "interaction-demo.mp4",
      ],
    },
    audio: {
      label: "Audio",
      count: 530,
      bytesMB: 74.2,
      archive: "design-archive-audio.zip",
      items: [
        { name: "voice-note-0042.ogg", meta: "Voice · 00:48", size: "420 KB" },
        { name: "design-review-call.m4a", meta: "Audio · 14:22", size: "12.6 MB" },
        { name: "ui-click-reference.wav", meta: "Audio · 00:04", size: "680 KB" },
      ],
      streamNames: [
        "voice-note-0042.ogg",
        "design-review-call.m4a",
        "ui-click-reference.wav",
        "voice-note-0043.ogg",
      ],
    },
    files: {
      label: "Files",
      count: 89,
      bytesMB: 71.4,
      archive: "design-archive-files.zip",
      items: [
        { name: "brand-kit-v4.pdf", meta: "Document · application/pdf", size: "18.4 MB" },
        { name: "grid-system-spec.pdf", meta: "Document · application/pdf", size: "6.2 MB" },
        { name: "icons-export.zip", meta: "Archive · application/zip", size: "9.8 MB" },
      ],
      streamNames: [
        "brand-kit-v4.pdf",
        "grid-system-spec.pdf",
        "icons-export.zip",
        "tokens-v1.json",
      ],
    },
  };

  const tabContainer = document.querySelector(".widget-tabs");
  const tabs = Array.from(document.querySelectorAll(".widget-tab"));
  const indicator = document.getElementById("tab-indicator");
  const subtitleEl = document.getElementById("widget-subtitle");
  const archiveEl = document.getElementById("exporter-archive");
  const metaEl = document.getElementById("exporter-meta");
  const pctEl = document.getElementById("exporter-pct");
  const btnExport = document.getElementById("btn-export");
  const progressTrack = document.getElementById("progress-track");
  const progressFill = document.getElementById("progress-fill");
  const fileEl = document.getElementById("exporter-file");
  const timeEl = document.getElementById("exporter-time");
  const mediaListEl = document.getElementById("media-list");

  const reducedMotion = window.matchMedia("(prefers-reduced-motion: reduce)").matches;

  let activeFilter = "all";
  let exportState = "idle"; // idle | running | done | stopped
  let rafId = null;
  let startTime = 0;
  let startedClock = "";
  let savedCountBeforeStop = 0;
  let currentPct = 0;

  function formatNumber(n) {
    return n.toLocaleString("en-US");
  }

  function formatClock() {
    const now = new Date();
    const hh = String(now.getHours()).padStart(2, "0");
    const mm = String(now.getMinutes()).padStart(2, "0");
    return `${hh}:${mm}`;
  }

  function moveIndicator(tab) {
    if (!tab || !tabContainer || !indicator) return;
    const containerRect = tabContainer.getBoundingClientRect();
    const tabRect = tab.getBoundingClientRect();
    const offsetX = tabRect.left - containerRect.left;
    indicator.style.width = `${tabRect.width}px`;
    indicator.style.transform = `translateX(${offsetX}px)`;
  }

  function renderMediaRows(filterKey, isDone) {
    if (!mediaListEl) return;
    const data = DATASETS[filterKey];
    mediaListEl.innerHTML = "";
    data.items.forEach((item) => {
      const li = document.createElement("li");
      li.className = isDone ? "media-row is-saved" : "media-row";

      const left = document.createElement("div");
      left.style.minWidth = "0";

      const name = document.createElement("div");
      name.className = "media-name mono";
      name.textContent = item.name;

      const sub = document.createElement("div");
      sub.className = "media-sub";
      sub.textContent = item.meta;

      left.appendChild(name);
      left.appendChild(sub);

      const right = document.createElement("span");
      right.className = "media-size tabular mono";
      right.textContent = isDone ? "Saved" : item.size;

      li.appendChild(left);
      li.appendChild(right);
      mediaListEl.appendChild(li);
    });
  }

  function stopExportLoop() {
    if (rafId !== null) {
      cancelAnimationFrame(rafId);
      rafId = null;
    }
  }

  function resetExporterUI() {
    stopExportLoop();
    exportState = "idle";
    currentPct = 0;
    const data = DATASETS[activeFilter];

    subtitleEl.textContent = `${formatNumber(data.count)} ${data.label === "All" ? "media items" : data.label.toLowerCase()} · ${data.bytesMB.toFixed(1)} MB`;
    archiveEl.textContent = data.archive;

    metaEl.className = "exporter-meta tabular";
    metaEl.textContent = `${formatNumber(data.count)} files · ${data.bytesMB.toFixed(1)} MB ready`;

    pctEl.hidden = true;
    pctEl.textContent = "0%";

    btnExport.className = "btn-export";
    btnExport.textContent = "Download ZIP";

    progressTrack.setAttribute("aria-valuenow", "0");
    progressFill.className = "progress-fill";
    progressFill.style.width = "0%";

    fileEl.textContent = "Ready to export to Download/MOVRA";
    timeEl.textContent = "";

    renderMediaRows(activeFilter, false);
  }

  function finishExport() {
    stopExportLoop();
    exportState = "done";
    currentPct = 100;
    const data = DATASETS[activeFilter];
    const finishedClock = formatClock();

    metaEl.className = "exporter-meta tabular is-done";
    metaEl.textContent = `Saved to Download/MOVRA`;

    pctEl.hidden = false;
    pctEl.textContent = "100%";

    btnExport.className = "btn-export is-done";
    btnExport.textContent = "Download again";

    progressTrack.setAttribute("aria-valuenow", "100");
    progressFill.className = "progress-fill is-done";
    progressFill.style.width = "100%";

    fileEl.textContent = `${formatNumber(data.count)} / ${formatNumber(data.count)} · ${data.bytesMB.toFixed(1)} MB`;
    timeEl.textContent = `Finished ${finishedClock}`;

    renderMediaRows(activeFilter, true);
  }

  function startExport() {
    stopExportLoop();
    exportState = "running";
    const data = DATASETS[activeFilter];
    startedClock = formatClock();
    savedCountBeforeStop = 0;

    btnExport.className = "btn-export is-stop";
    btnExport.textContent = "Stop";

    pctEl.hidden = false;
    progressFill.className = "progress-fill";
    metaEl.className = "exporter-meta tabular";
    timeEl.textContent = `Started ${startedClock}`;

    if (reducedMotion) {
      finishExport();
      return;
    }

    const durationMs = 2800;
    startTime = performance.now();

    function tick(now) {
      if (exportState !== "running") return;
      const elapsed = now - startTime;
      const raw = Math.min(1, elapsed / durationMs);
      // Slight ease-out curve for realistic transfer feel
      const progress = 1 - Math.pow(1 - raw, 1.45);
      const pct = Math.min(100, Math.round(progress * 100));
      const doneFiles = Math.min(data.count, Math.round(data.count * progress));
      const doneMB = (data.bytesMB * progress).toFixed(1);

      currentPct = pct;
      savedCountBeforeStop = doneFiles;

      pctEl.textContent = `${pct}%`;
      progressFill.style.width = `${progress * 100}%`;
      progressTrack.setAttribute("aria-valuenow", String(pct));
      metaEl.textContent = `${formatNumber(doneFiles)} / ${formatNumber(data.count)} · ${doneMB} / ${data.bytesMB.toFixed(1)} MB`;

      const streamIndex = Math.min(
        data.streamNames.length - 1,
        Math.floor(progress * data.streamNames.length)
      );
      fileEl.textContent = data.streamNames[streamIndex];

      if (raw >= 1) {
        finishExport();
      } else {
        rafId = requestAnimationFrame(tick);
      }
    }

    rafId = requestAnimationFrame(tick);
  }

  function cancelExport() {
    stopExportLoop();
    exportState = "stopped";
    const data = DATASETS[activeFilter];

    metaEl.className = "exporter-meta tabular is-stopped";
    metaEl.textContent = `Stopped · ${formatNumber(savedCountBeforeStop)} / ${formatNumber(data.count)} saved`;

    btnExport.className = "btn-export";
    btnExport.textContent = "Download ZIP";

    progressFill.className = "progress-fill is-stopped";
    fileEl.textContent = `Cancelled at ${currentPct}%`;
    timeEl.textContent = `Started ${startedClock}`;
  }

  tabs.forEach((tab) => {
    tab.addEventListener("click", () => {
      const nextFilter = tab.dataset.filter;
      if (!nextFilter || !DATASETS[nextFilter]) return;

      activeFilter = nextFilter;
      tabs.forEach((t) => {
        const selected = t === tab;
        t.classList.toggle("is-active", selected);
        t.setAttribute("aria-selected", String(selected));
        t.setAttribute("tabindex", selected ? "0" : "-1");
      });

      moveIndicator(tab);
      resetExporterUI();
    });

    tab.addEventListener("keydown", (event) => {
      const index = tabs.indexOf(tab);
      if (event.key === "ArrowRight") {
        event.preventDefault();
        const next = tabs[(index + 1) % tabs.length];
        next.focus();
        next.click();
      } else if (event.key === "ArrowLeft") {
        event.preventDefault();
        const prev = tabs[(index - 1 + tabs.length) % tabs.length];
        prev.focus();
        prev.click();
      }
    });
  });

  if (btnExport) {
    btnExport.addEventListener("click", () => {
      if (exportState === "running") {
        cancelExport();
      } else {
        startExport();
      }
    });
  }

  // Initial widget state
  const initialTab = tabs.find((t) => t.classList.contains("is-active")) || tabs[0];
  resetExporterUI();
  requestAnimationFrame(() => moveIndicator(initialTab));
  if (document.fonts && document.fonts.ready) {
    document.fonts.ready.then(() => {
      const active = tabs.find((t) => t.classList.contains("is-active"));
      moveIndicator(active);
    });
  }
  window.addEventListener("resize", () => {
    const active = tabs.find((t) => t.classList.contains("is-active"));
    moveIndicator(active);
  });

  // Build command copy button
  const btnCopy = document.getElementById("btn-copy");
  const buildCommands = document.getElementById("build-commands");
  let copyResetTimer = null;

  if (btnCopy && buildCommands) {
    btnCopy.addEventListener("click", async () => {
      const text = buildCommands.textContent.trim();
      let copied = false;
      try {
        await navigator.clipboard.writeText(text);
        copied = true;
      } catch {
        const ta = document.createElement("textarea");
        ta.value = text;
        ta.setAttribute("readonly", "");
        ta.style.position = "fixed";
        ta.style.opacity = "0";
        document.body.appendChild(ta);
        ta.select();
        try {
          copied = document.execCommand("copy");
        } catch {
          copied = false;
        } finally {
          document.body.removeChild(ta);
        }
      }

      if (copied) {
        btnCopy.textContent = "Copied ✓";
        btnCopy.classList.add("is-copied");
        if (copyResetTimer) clearTimeout(copyResetTimer);
        copyResetTimer = setTimeout(() => {
          btnCopy.textContent = "Copy";
          btnCopy.classList.remove("is-copied");
        }, 2000);
      }
    });
  }

  // Subtle IntersectionObserver reveal
  const revealItems = document.querySelectorAll(".reveal");
  if (!reducedMotion && "IntersectionObserver" in window && revealItems.length > 0) {
    document.documentElement.classList.add("has-reveal");
    const observer = new IntersectionObserver(
      (entries, obs) => {
        entries.forEach((entry) => {
          if (entry.isIntersecting) {
            entry.target.classList.add("is-visible");
            obs.unobserve(entry.target);
          }
        });
      },
      { threshold: 0.12, rootMargin: "0px 0px -24px 0px" }
    );
    revealItems.forEach((el) => observer.observe(el));
  } else {
    revealItems.forEach((el) => el.classList.add("is-visible"));
  }
})();
