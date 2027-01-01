<script setup>
import { onMounted, onUnmounted, ref, watch } from 'vue'

const menuOpen = ref(false)
const isDark = ref(true)
const activeScreenshot = ref(0)
const openFaq = ref(0)
const year = new Date().getFullYear()
const baseUrl = import.meta.env.BASE_URL
const logoUrl = `${baseUrl}gstore-logo.svg`
const screenshotUrl = (file) => `${baseUrl}screenshots/${file}`
const screenshots = [
  { file: 'screenshot-02.webp', label: 'App discovery' },
  { file: 'screenshot-03.webp', label: 'Top charts' },
  { file: 'screenshot-04.webp', label: 'App details' },
  { file: 'screenshot-05.webp', label: 'Automatic patching' },
  { file: 'screenshot-01.webp', label: 'GStore startup' },
]
const features = [
  { n: '01', title: 'Find your next app', copy: 'Search and browse Android applications in a familiar, lightweight store.', icon: '⌕' },
  { n: '02', title: 'Built for AOSP', copy: 'Made for devices that ship without Google Mobile Services, including custom systems and Android head units.', icon: '◉' },
  { n: '03', title: 'Compatibility, built in', copy: 'Supported apps can be patched automatically to work better with a compatible microG setup.', icon: '↗' },
]
const faqs = [
  { q: 'Do I need root access?', a: 'No. GStore’s supported download and patching workflow is designed to work without root access.' },
  { q: 'Will every app work with microG?', a: 'No. Compatibility depends on the app, Android version, device, and installed microG implementation. GStore applies supported modifications, but cannot guarantee every app will work.' },
  { q: 'Where can I get GStore?', a: 'Download the latest APK from the GStore GitHub Releases page. Read the release notes and review the permissions before installing.' },
]
let slideshowTimer

onMounted(() => {
  const savedTheme = localStorage.getItem('gstore-theme')
  isDark.value = savedTheme === 'dark' || (savedTheme !== 'light' && window.matchMedia('(prefers-color-scheme: dark)').matches)
  if (!window.matchMedia('(prefers-reduced-motion: reduce)').matches) {
    slideshowTimer = window.setInterval(() => {
      activeScreenshot.value = (activeScreenshot.value + 1) % screenshots.length
    }, 5000)
  }
})

onUnmounted(() => window.clearInterval(slideshowTimer))

watch(isDark, (dark) => {
  document.documentElement.dataset.theme = dark ? 'dark' : 'light'
  localStorage.setItem('gstore-theme', dark ? 'dark' : 'light')
})
</script>

<template>
  <div class="min-h-screen overflow-hidden bg-[var(--page)] text-[var(--ink)]">
    <header
      class="mx-auto flex h-[70px] w-[calc(100%-40px)] max-w-[1160px] items-center justify-between border-b border-[var(--line)] md:h-[88px] md:w-[calc(100%-64px)]">
      <a class="flex items-center gap-2.5 font-display text-[21px] font-bold tracking-[-.8px]" href="#top"
        aria-label="GStore home">
        <img class="h-[31px] w-[31px] rounded-[9px]" :src="logoUrl" alt="" />
        <span>GStore<span class="text-[var(--accent)]">.</span></span>
      </a>
      <button
        class="rounded border border-[var(--line)] px-3 py-2 font-mono text-[10px] uppercase tracking-wider md:hidden"
        type="button" :aria-expanded="menuOpen" aria-label="Toggle navigation"
        @click="menuOpen = !menuOpen">{{ menuOpen ? 'Close' : 'Menu' }}</button>
      <nav
        :class="['z-10 items-center gap-8 text-[13px] text-[var(--muted)] max-md:absolute max-md:top-[69px] max-md:left-0 max-md:right-0 max-md:flex-col max-md:items-stretch max-md:gap-0 max-md:border-b max-md:border-[var(--line)] max-md:bg-[var(--surface)] max-md:px-5 max-md:py-4', menuOpen ? 'max-md:flex' : 'max-md:hidden', 'md:flex']"
        aria-label="Main navigation">
        <a class="py-3 transition hover:text-[var(--accent)] md:py-0" href="#features"
          @click="menuOpen = false">Features</a>
        <a class="py-3 transition hover:text-[var(--accent)] md:py-0" href="#how-it-works" @click="menuOpen = false">How
          it works</a>
        <a class="py-3 transition hover:text-[var(--accent)] md:py-0" href="#faq" @click="menuOpen = false">FAQ</a>
        <button
          class="my-2 inline-flex items-center gap-2 rounded border border-[var(--line)] bg-transparent px-3 py-2 text-[12px] text-[var(--ink)] transition hover:bg-[var(--surface)] md:my-0"
          type="button" :aria-label="isDark ? 'Switch to light mode' : 'Switch to dark mode'"
          @click="isDark = !isDark"><span class="text-[16px] text-[var(--accent)]"
            aria-hidden="true">{{ isDark ? '☼' : '☾' }}</span>{{ isDark ? 'Light' : 'Dark' }}</button>
        <a class="rounded border border-[var(--line)] px-4 py-2.5 text-[var(--ink)] transition hover:border-[var(--accent)]"
          href="https://github.com/GStore0/GStore" target="_blank" rel="noreferrer">Source <span
            class="ml-1 text-[var(--accent)]">↗</span></a>
      </nav>
    </header>

    <main id="top">
      <section
        class="relative mx-auto grid min-h-[620px] w-[calc(100%-40px)] max-w-[1160px] items-center gap-2 py-16 md:w-[calc(100%-64px)] md:grid-cols-[1.05fr_.95fr] md:py-20">
        <div class="relative z-[1] pb-6">
          <div class="font-mono text-[11px] tracking-[1.3px] text-[var(--muted)]"><span
              class="mr-2 inline-block h-[7px] w-[7px] rounded-full bg-[var(--accent)] shadow-[0_0_11px_var(--accent)]"></span>OPEN
            SOURCE · ANDROID</div>
          <h1
            class="mt-7 mb-6 font-display text-[clamp(3.5rem,7vw,5.375rem)] font-semibold leading-[.98] tracking-[-5px]">
            Your apps.<br /><em class="not-italic text-[var(--accent)]">Your Android.</em></h1>
          <p class="max-w-[475px] text-[15px] leading-7 text-[var(--muted)]">An app store for AOSP devices without
            built-in Google services. Discover apps, download them, and get supported microG compatibility patches along
            the way.</p>
          <div class="mt-8 flex flex-wrap items-center gap-x-6 gap-y-2">
            <a class="inline-flex h-[49px] items-center gap-6 rounded-sm bg-[var(--brand)] px-5 text-[13px] font-semibold text-white transition hover:-translate-y-0.5 hover:bg-[#4a58dc]"
              href="https://github.com/GStore0/GStore/releases/latest">Get GStore <span class="text-[17px]">↗</span></a>
            <a class="inline-flex items-center gap-3 text-[13px] font-semibold text-[var(--ink)] transition hover:text-[var(--accent)]"
              href="https://github.com/GStore0/GStore">Explore the project <span
                class="text-[17px] text-[var(--accent)]">↗</span></a>
          </div>
          <div class="mt-11 flex flex-wrap items-center gap-3 font-mono text-[10px] text-[var(--muted)]"><span
              class="text-[17px] text-[var(--accent)]">⌁</span>No root required <i
              class="h-[3px] w-[3px] rounded-full bg-[var(--muted)]"></i>Community maintained <i
              class="h-[3px] w-[3px] rounded-full bg-[var(--muted)]"></i>GPL-3.0-or-later</div>
        </div>

        <div class="relative flex h-[500px] items-center justify-center md:h-[530px]"
          aria-label="Screenshots of the GStore Android app">
          <div class="absolute h-[355px] w-[min(550px,100%)] rotate-[-27deg] rounded-[50%] border border-[var(--line)]">
          </div>
          <div
            class="absolute h-[290px] w-[min(470px,90%)] rotate-[31deg] rounded-[50%] border border-[var(--line)] opacity-60">
          </div>
          <span class="absolute top-[17%] right-[5%] text-2xl text-[var(--accent)]">✳</span><span
            class="absolute bottom-[20%] left-[7%] text-lg text-[var(--accent)]">✳</span>
          <div
            class="relative z-[1] aspect-[244/492] w-[244px] rotate-[5deg] overflow-hidden rounded-[34px] border-[7px] border-[#10164f] bg-[#10164f] shadow-[0_35px_80px_#0009] max-[650px]:rotate-[4deg] max-[650px]:scale-90">
            <div
              class="flex h-full w-[500%] transition-transform duration-[550ms] ease-[cubic-bezier(.22,.75,.25,1)] motion-reduce:transition-none"
              :style="{ transform: `translateX(-${activeScreenshot * 20}%)` }">
              <img v-for="shot in screenshots" :key="shot.file" class="h-full w-[20%] flex-[0_0_20%] object-contain"
                :src="screenshotUrl(shot.file)" :alt="`GStore ${shot.label} screen`" />
            </div>
          </div>
          <div
            class="absolute right-0 bottom-[75px] z-[2] flex h-[112px] w-[226px] rotate-[-3deg] items-center gap-3 rounded border border-[#424b91] bg-[#1c2250] p-2.5 shadow-[0_15px_35px_#0007] max-[650px]:right-[-12px] max-[650px]:bottom-[130px] max-[650px]:scale-[.88]">
            <img class="h-[90px] w-[52px] rounded-[3px] object-cover" :src="screenshotUrl('screenshot-05.webp')"
              alt="GStore patching complete screen" />
            <div><strong class="block text-[10px] text-white">Automatic patching</strong><small
                class="mt-1 block text-[8px] text-[#b5bce5]">See GStore in action</small></div>
            <span class="ml-auto mb-auto h-[7px] w-[7px] rounded-full bg-[var(--accent)]"></span>
          </div>
          <div class="absolute bottom-[35px] left-[18px] z-[3] flex items-center gap-[7px]" role="group"
            aria-label="Choose a GStore screenshot">
            <button v-for="(shot, index) in screenshots" :key="shot.file"
              class="h-[7px] rounded-full bg-[#737a9d] transition-[width,background] duration-200 motion-reduce:transition-none"
              :class="activeScreenshot === index ? 'w-5 bg-[var(--accent)]' : 'w-[7px]'" type="button"
              :aria-label="shot.label" :aria-pressed="activeScreenshot === index"
              @click="activeScreenshot = index"></button>
          </div>
          <div
            class="absolute right-[18px] bottom-3 left-[18px] flex justify-between font-mono text-[9px] tracking-[1px] text-[var(--muted)]">
            <span>REAL GSTORE SCREENSHOTS</span><span>{{ String(activeScreenshot + 1).padStart(2, '0') }} / 05</span>
          </div>
        </div>
        <a class="hidden items-center gap-2 font-mono text-[9px] tracking-[1px] text-[var(--muted)] md:absolute md:bottom-8 md:left-0 md:flex"
          href="#features"><span class="h-6 w-px bg-[var(--accent)]"></span>SCROLL TO EXPLORE</a>
      </section>

      <div class="flex h-[54px] scale-[1.02] items-center overflow-hidden bg-[var(--brand)] text-white">
        <div
          class="animate-marquee flex w-full min-w-max items-center justify-around gap-8 whitespace-nowrap font-mono text-[11px] tracking-[1px]">
          <template v-for="n in 4" :key="n"><span>OPEN BY DESIGN</span><b>✳</b><span>MADE FOR
              AOSP</span><b>✳</b><span>NO ROOT REQUIRED</span><b>✳</b><span>COMMUNITY POWERED</span><b>✳</b></template>
        </div>
      </div>

      <section id="features" class="mx-auto w-[calc(100%-40px)] max-w-[1160px] py-24 md:w-[calc(100%-64px)] md:py-36">
        <div class="mb-14 flex flex-col justify-between gap-6 md:flex-row md:items-end">
          <div>
            <div class="font-mono text-[11px] tracking-[1.3px] text-[var(--muted)]">01 / MADE TO FIT</div>
            <h2 class="mt-5 font-display text-5xl font-semibold leading-none tracking-[-3px] md:text-[57px]">More
              freedom.<br /><em class="not-italic text-[var(--accent)]">Less friction.</em></h2>
          </div>
          <p class="mb-1 max-w-[350px] text-sm leading-7 text-[var(--muted)]">GStore brings app discovery and
            compatibility tools together for the Android devices that need them most.</p>
        </div>
        <div class="grid gap-3.5 md:grid-cols-3">
          <article v-for="feature in features" :key="feature.n"
            class="relative min-h-[220px] border border-[var(--line)] bg-gradient-to-br from-[var(--surface-raised)] to-[var(--surface)] p-6">
            <div class="flex justify-between font-mono text-[10px] text-[var(--muted)]"><span>{{ feature.n }} /
                03</span><span class="font-display text-[28px] text-[var(--accent)]">{{ feature.icon }}</span></div>
            <h3 class="mt-7 mb-2 font-display text-xl font-medium tracking-[-.5px]">{{ feature.title }}</h3>
            <p class="max-w-[285px] text-[13px] leading-[1.65] text-[var(--muted)]">{{ feature.copy }}</p>
            <div class="absolute bottom-0 left-6 h-0.5 w-[42px] bg-[var(--accent)]"></div>
          </article>
        </div>
      </section>

      <section id="how-it-works" class="bg-[var(--how-bg)] py-20 text-[var(--how-ink)] md:py-24">
        <div
          class="mx-auto grid w-[calc(100%-40px)] max-w-[1160px] gap-12 md:w-[calc(100%-64px)] md:grid-cols-[.85fr_1.15fr] md:gap-24">
          <div>
            <div class="font-mono text-[11px] tracking-[1.3px] text-[var(--how-muted)]">02 / SIMPLE BY DESIGN</div>
            <h2 class="mt-5 font-display text-[51px] font-semibold leading-none tracking-[-3px] md:text-[57px]">From
              search<br />to <em class="not-italic text-[var(--how-accent)]">installed.</em></h2>
            <p class="mt-5 max-w-[320px] text-sm leading-7 text-[var(--how-muted)]">Get started in a few steps. No
              system partition changes or root access required for the supported workflow.</p><a
              class="mt-5 inline-flex items-center gap-3 border-b border-[var(--how-border)] py-2 text-xs font-semibold"
              href="https://github.com/GStore0/GStore#installation">Read the installation guide <span
                class="text-base">↗</span></a>
          </div>
          <div class="self-center">
            <article
              v-for="(step, index) in [{ title: 'Install GStore', copy: 'Get the latest APK from GitHub Releases and open it on your Android device.' }, { title: 'Find an app', copy: 'Search for an app, then choose the version you want to download.' }, { title: 'Get compatible', copy: 'When available, GStore applies supported microG compatibility changes before install.' }]"
              :key="step.title"
              class="grid grid-cols-[44px_1fr_25px] gap-4 border-b border-[var(--how-border)] py-5 first:border-t">
              <span class="pt-1 font-mono text-[11px] text-[var(--how-step)]">0{{ index + 1 }}</span>
              <div>
                <h3 class="mb-1 font-display text-[19px] font-semibold">{{ step.title }}</h3>
                <p class="max-w-[430px] text-xs leading-6 text-[var(--how-muted)]">{{ step.copy }}</p>
              </div><span class="text-xl">{{ index === 2 ? '↗' : '↘' }}</span>
            </article>
          </div>
        </div>
      </section>

      <section
        class="mx-auto my-14 flex w-[calc(100%-40px)] max-w-[1160px] flex-wrap items-center gap-4 border border-[var(--line)] bg-[var(--surface)] p-5 md:my-20 md:w-[calc(100%-64px)] md:p-8">
        <div
          class="grid h-12 w-12 place-items-center rounded-xl border border-[var(--line)] bg-[var(--page)] font-display text-xl font-bold">
          G</div>
        <div class="min-w-[200px] flex-1">
          <div class="font-mono text-[9px] tracking-[1px] text-[var(--muted)]">BUILT FOR YOUR DEVICE</div>
          <h2 class="mt-1 font-display text-xl font-medium">Android, on your terms.</h2>
          <p class="mt-1 text-[11px] text-[var(--muted)]">For AOSP devices, custom Android systems, and head units
            without built-in Google Mobile Services.</p>
        </div>
        <a class="inline-flex h-11 items-center gap-4 rounded-sm bg-[var(--brand)] px-4 text-xs font-semibold text-white"
          href="https://github.com/GStore0/GStore/releases/latest">Download the APK <span class="text-base">↗</span></a>
      </section>

      <section id="faq" class="border-y border-[var(--line)] bg-[var(--surface)] py-20 md:py-24">
        <div
          class="mx-auto grid w-[calc(100%-40px)] max-w-[1160px] gap-11 md:w-[calc(100%-64px)] md:grid-cols-[.85fr_1.15fr] md:gap-24">
          <div>
            <div class="font-mono text-[11px] tracking-[1.3px] text-[var(--muted)]">03 / GOOD TO KNOW</div>
            <h2 class="mt-5 font-display text-5xl font-semibold leading-none tracking-[-3px]">A few quick<br /><em
                class="not-italic text-[var(--accent)]">answers.</em></h2>
            <p class="mt-5 max-w-[300px] text-[13px] leading-6 text-[var(--muted)]">Want the full details? The project
              README has setup instructions, tested apps, and known limitations.</p><a
              class="mt-5 inline-flex items-center gap-3 border-b border-[var(--line)] py-2 text-xs font-semibold text-[var(--accent)]"
              href="https://github.com/GStore0/GStore#readme">Visit the README <span class="text-base">↗</span></a>
          </div>
          <div>
            <article v-for="(faq, index) in faqs" :key="faq.q" class="border-b border-[var(--line)] first:border-t">
              <button
                class="flex w-full items-center justify-between gap-5 py-5 text-left font-display text-[15px] font-medium"
                type="button" :aria-expanded="openFaq === index"
                @click="openFaq = openFaq === index ? -1 : index"><span>{{ faq.q }}</span><b
                  class="text-xl font-normal text-[var(--accent)]">{{ openFaq === index ? '−' : '+' }}</b></button>
              <p v-if="openFaq === index" class="mb-5 mr-8 max-w-[510px] text-xs leading-6 text-[var(--muted)]">
                {{ faq.a }}</p>
            </article>
          </div>
        </div>
      </section>
    </main>

    <footer class="mx-auto w-[calc(100%-40px)] max-w-[1160px] pt-10 md:w-[calc(100%-64px)]">
      <a class="flex items-center gap-2.5 font-display text-[21px] font-bold tracking-[-.8px]" href="#top"><img
          class="h-[31px] w-[31px] rounded-[9px]" :src="logoUrl" alt="" />GStore<span
          class="-ml-2 text-[var(--accent)]">.</span></a>
      <p class="mt-3 mb-7 text-xs text-[var(--muted)]">An independent project for a more open Android.</p>
      <div class="flex flex-wrap gap-6 text-[11px] text-[var(--muted)]"><a class="hover:text-[var(--accent)]"
          href="https://github.com/GStore0/GStore">GitHub ↗</a><a class="hover:text-[var(--accent)]"
          href="https://t.me/GStore000">Telegram ↗</a><a class="hover:text-[var(--accent)]"
          href="https://github.com/GStore0/GStore/blob/master/LICENSE">GPL-3.0+</a></div>
      <div
        class="mt-9 flex flex-wrap justify-between gap-3 border-t border-[var(--line)] py-5 font-mono text-[9px] text-[var(--muted)]">
        <span>© {{ year }} GStore contributors</span><span>Not affiliated with Google or microG.</span><a
          class="text-[var(--accent)]" href="#top">BACK TO TOP ↑</a></div>
    </footer>
  </div>
</template>
