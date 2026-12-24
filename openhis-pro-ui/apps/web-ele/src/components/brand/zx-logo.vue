<script lang="ts" setup>
/**
 * ZX 品牌标：内联 SVG + currentColor，颜色跟主题主色走，避免 favicon/旧色图缓存。
 */
defineOptions({ name: 'ZxLogo' });

withDefaults(
  defineProps<{
    width?: number | string;
    color?: string;
    title?: string;
  }>(),
  {
    width: 42,
    color: 'hsl(var(--primary))',
    title: 'ZX',
  },
);

const PATH_D =
  'M458 311L412 256L404 250L343 312L307 339L278 355L249 366L205 375L164 376L147 371L143 365L144 353L151 338L172 308L220 253L309 162L277 145L237 132L167 197L108 256L60 313L44 338L29 372L24 396L26 425L35 444L49 459L74 474L95 481L127 486L162 487L191 485L235 477L286 459L318 442L345 424L396 380Z M712 48L702 39L686 30L660 24L630 26L605 34L575 51L549 72L509 114L472 160L529 225L583 154L616 119L648 98L658 95L675 95L687 100L698 112L702 124L702 142L695 166L670 207L691 186L707 165L720 143L727 123L730 107L729 82L724 66Z M43 103L35 131L34 163L43 147L66 129L93 119L142 112L198 113L230 118L269 129L311 149L353 180L404 230L521 368L563 411L593 434L616 446L635 451L650 452L668 449L682 443L701 429L712 417L728 392L735 376L746 336L749 302L738 326L727 341L716 351L701 359L676 362L653 356L641 350L617 333L578 296L461 165L419 124L393 102L353 74L293 44L246 30L201 24L166 24L128 30L101 40L78 55L56 79Z';
</script>

<template>
  <svg
    class="zx-logo"
    xmlns="http://www.w3.org/2000/svg"
    viewBox="0 0 774 512"
    fill="none"
    role="img"
    :aria-label="title"
    :width="width"
    :style="{ color }"
  >
    <title>{{ title }}</title>
    <path :d="PATH_D" fill-rule="evenodd" fill="currentColor" />
  </svg>
</template>

<style scoped>
.zx-logo {
  display: block;
  height: auto;
  overflow: visible;
  flex-shrink: 0;
}
</style>
