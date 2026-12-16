const demo = document.querySelector('.demo');
const options = document.querySelectorAll('.choices button');
const labels = { move: 'Slide to point', scroll: 'Two fingers up or down', switch: 'Swipe from A to B' };
function replay() {
  for (const animation of demo.getAnimations({ subtree: true })) {
    animation.currentTime = 0;
    animation.play();
  }
}
const visible = new IntersectionObserver(([entry]) => {
  if (entry.isIntersecting) {
    replay();
    visible.disconnect();
  }
}, { threshold: .5 });
visible.observe(demo);
for (const button of options) {
  button.addEventListener('click', () => {
    for (const option of options) option.setAttribute('aria-pressed', String(button === option));
    demo.dataset.mode = button.dataset.mode;
    replay();
    demo.querySelector('.description').textContent = labels[button.dataset.mode];
  });
}
