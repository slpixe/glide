// The OS preference sets the default. The visitor can override it for this page.
const root = document.documentElement;
const reduced = matchMedia('(prefers-reduced-motion: reduce)');
const controls = document.querySelectorAll('.motion-toggle');
const scenes = document.querySelectorAll('[data-scene]');
const demo = document.querySelector('.demo');
const choices = document.querySelectorAll('.choices button');
const labels = {
  move: 'Slide to point · Tap to click',
  scroll: 'Two fingers up or down',
  switch: 'Swipe between A and B'
};

function motion(enabled) {
  root.dataset.motion = enabled ? 'on' : 'off';
  for (const control of controls) {
    control.setAttribute('aria-pressed', String(enabled));
    control.title = enabled ? 'Pause page motion' : 'Play page motion';
    control.querySelector('span').textContent = enabled ? 'Motion on' : 'Motion off';
    control.querySelector('use').setAttribute('href', enabled ? '#pause' : '#play');
  }
}

motion(!reduced.matches);
for (const control of controls) {
  control.hidden = false;
  control.addEventListener('click', () => motion(root.dataset.motion !== 'on'));
}
reduced.addEventListener('change', () => motion(!reduced.matches));

// Pause out-of-view scenes, including the decorative lights behind the phone.
const observer = new IntersectionObserver(entries => {
  for (const entry of entries) entry.target.toggleAttribute('data-visible', entry.isIntersecting);
});
for (const scene of scenes) observer.observe(scene);
function updateVisibility() {
  root.toggleAttribute('data-away', document.hidden);
}
updateVisibility();
document.addEventListener('visibilitychange', updateVisibility);

const pad = document.querySelector('.pad-scene');
const settings = document.querySelector('.product');
const changeView = document.querySelector('.preview-switch');
const dots = pad.querySelector('button');
const done = settings.querySelector('button');
function showSettings(open) {
  pad.hidden = open;
  settings.hidden = !open;
  changeView.querySelector('span').textContent = open ? 'Back to trackpad' : 'View settings';
}
changeView.hidden = dots.hidden = false;
changeView.addEventListener('click', () => showSettings(settings.hidden));
dots.addEventListener('click', () => {
  showSettings(true);
  done.focus({preventScroll:true});
});
done.addEventListener('click', () => {
  showSettings(false);
  dots.focus({preventScroll:true});
});
document.querySelector('.preview').addEventListener('keydown', event => {
  if (event.key === 'Escape' && !settings.hidden) done.click();
});

for (const button of choices) {
  button.addEventListener('click', () => {
    for (const choice of choices) choice.setAttribute('aria-pressed', String(choice === button));
    demo.dataset.mode = button.dataset.mode;
    demo.querySelector('.description').textContent = labels[button.dataset.mode];
    for (const animation of demo.getAnimations({subtree:true})) animation.currentTime = 0;
  });
}
