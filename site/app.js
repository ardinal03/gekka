const PRESETS = [
  { id: "gold_200", name: "Gold 200", cat: "analog", catLabel: "Analog", pick: true, hint: "Golden warmth that works great for sunset & portraits.", fx: ["Grain: Soft"], colors: ["#5C3B1E", "#C88A3B", "#F2C97D"] },
  { id: "superia_400", name: "Superia 400", cat: "analog", catLabel: "Analog", pick: false, hint: "Crisp emerald shadows; great for streets & overcast days.", fx: ["Grain: Soft"], colors: ["#223836", "#4E7B6D", "#C2B89A"] },
  { id: "cine_800t", name: "Cine 800T", cat: "analog", catLabel: "Analog", pick: true, hint: "Tungsten night cinema with authentic red-orange halation.", fx: ["Grain: Soft", "Glow: Halation"], colors: ["#0E2638", "#245A6E", "#D95338"] },
  { id: "koda_64", name: "Koda 64", cat: "analog", catLabel: "Analog", pick: false, hint: "Rich classic slide color; built for harsh sun & architecture.", fx: ["Clean Optics"], colors: ["#4A261B", "#A84A28", "#D9A75A"] },
  { id: "velvia_50", name: "Velvia 50", cat: "analog", catLabel: "Analog", pick: false, hint: "Vivid dramatic saturation; ideal for landscapes & skies.", fx: ["Clean Optics"], colors: ["#184A5E", "#388A65", "#E69938"] },
  { id: "hp5_400_bw", name: "HP5 400 (B&W)", cat: "analog", catLabel: "Analog", pick: false, hint: "Soft classic monochrome for candid expressions.", fx: ["Grain: Soft", "B&W"], colors: ["#262628", "#78787D", "#C8C8CE"] },
  { id: "trix_400_bw", name: "Tri-X 400 (B&W)", cat: "analog", catLabel: "Analog", pick: false, hint: "Punchy dramatic monochrome for bold shadow play.", fx: ["Grain: Coarse", "B&W"], colors: ["#0B0B0D", "#4B4B50", "#EAEAEF"] },
  { id: "cyber_2004", name: "Cyber 2004", cat: "ccd", catLabel: "2000s", pick: true, hint: "Early-2000s CCD digicam vibe; perfect for hangouts.", fx: ["Grain: Soft", "Date"], colors: ["#283E58", "#6892B8", "#E0D5C2"] },
  { id: "finepix_chrome", name: "FinePix Chrome", cat: "ccd", catLabel: "2000s", pick: false, hint: "Bright retro pop for cafes & colorful subjects.", fx: ["Date"], colors: ["#2E4D4A", "#D67B42", "#F0C66B"] },
  { id: "dv_cam_2001", name: "DV Cam 2001", cat: "ccd", catLabel: "2000s", pick: false, hint: "Nostalgic camcorder grain, soft glow & quartz date.", fx: ["Grain: Coarse", "Glow", "Date"], colors: ["#313A32", "#757E65", "#C4A573"] },
  { id: "dslr_classic", name: "DSLR Classic", cat: "ccd", catLabel: "2000s", pick: false, hint: "Natural 2000s full-frame skin tones for portraits.", fx: ["Clean Optics"], colors: ["#3C3028", "#9A745B", "#DFC4A8"] },
  { id: "party_flash", name: "Party Flash", cat: "ccd", catLabel: "2000s", pick: false, hint: "Night point-and-shoot flash look (prompts flash ON).", fx: ["Grain: Soft", "Glow", "Date"], colors: ["#1E1B2E", "#8C4B68", "#F2C88B"] },
  { id: "cinema_2383", name: "Cinema 2383", cat: "modern", catLabel: "Modern", pick: true, hint: "Theatrical 2383 print emulation with protected skin tones.", fx: ["Grain: Soft"], colors: ["#15333E", "#3F6C74", "#D69C68"] },
  { id: "docu_neutral", name: "Docu Neutral", cat: "modern", catLabel: "Modern", pick: true, hint: "Honest editorial tones for food & everyday travel.", fx: ["Clean Optics"], colors: ["#2E3035", "#6E737D", "#C5C7CC"] },
  { id: "editorial_matte", name: "Editorial Matte", cat: "modern", catLabel: "Modern", pick: false, hint: "Soft magazine matte with Pro-Mist bloom for outfits & interiors.", fx: ["Glow: Pro-Mist"], colors: ["#4A3E36", "#9E8875", "#DFCFC0"] },
  { id: "neon_night", name: "Neon Night", cat: "modern", catLabel: "Modern", pick: false, hint: "Cool indigo-violet glow built for night cityscapes.", fx: ["Glow: Neon Mist"], colors: ["#121A3B", "#4B398C", "#C956A6"] },
  { id: "leica_mono_bw", name: "Leica Mono (B&W)", cat: "modern", catLabel: "Modern", pick: false, hint: "Razor-clean architectural monochrome with deep blacks.", fx: ["B&W"], colors: ["#09090A", "#5E5E63", "#F2F2F5"] },
];

const grid = document.getElementById("preset-grid");
const filterBtns = document.querySelectorAll(".filter-btn");

function renderPresets(filter) {
  const list = PRESETS.filter((p) => {
    if (filter === "picks") return p.pick;
    if (filter === "all") return true;
    return p.cat === filter;
  });
  grid.innerHTML = list
    .map(
      (p) => `
      <article class="preset-card">
        <div class="preset-swatch" style="background: linear-gradient(135deg, ${p.colors[0]}, ${p.colors[1]}, ${p.colors[2]});"></div>
        <div class="preset-top">
          <span class="preset-name">${p.name}</span>
          <span class="preset-cat">${p.pick ? "Daily Pick · " : ""}${p.catLabel}</span>
        </div>
        <p class="preset-hint">${p.hint}</p>
        <div class="preset-fx">
          ${p.fx.map((f) => `<span class="fx-pill">${f}</span>`).join("")}
        </div>
      </article>`
    )
    .join("");
}

filterBtns.forEach((btn) => {
  btn.addEventListener("click", () => {
    filterBtns.forEach((b) => {
      b.classList.remove("active");
      b.setAttribute("aria-selected", "false");
    });
    btn.classList.add("active");
    btn.setAttribute("aria-selected", "true");
    renderPresets(btn.dataset.filter);
  });
});
renderPresets("picks");

// Mobile menu toggle
const menuToggle = document.getElementById("menu-toggle");
const navLinks = document.getElementById("nav-links");
if (menuToggle && navLinks) {
  menuToggle.addEventListener("click", () => {
    const open = navLinks.classList.toggle("open");
    menuToggle.setAttribute("aria-expanded", String(open));
  });
  navLinks.querySelectorAll("a").forEach((a) => {
    a.addEventListener("click", () => {
      navLinks.classList.remove("open");
      menuToggle.setAttribute("aria-expanded", "false");
    });
  });
}

// Subtle desktop ambient cursor glow
const cursor = document.getElementById("ambient-cursor");
if (cursor && window.matchMedia("(pointer: fine)").matches) {
  window.addEventListener("pointermove", (e) => {
    cursor.style.opacity = "1";
    cursor.style.left = `${e.clientX}px`;
    cursor.style.top = `${e.clientY}px`;
  });
}
