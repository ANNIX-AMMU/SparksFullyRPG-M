(function (root) {
  'use strict';
  const creatives = [
    {
      title: 'Ember Road in 3D',
      copy: 'Install seven custom scene meshes and textures from the 3D Edition update bar.',
      action: 'How to get it',
      details: 'In the Android app, tap Check GitHub under 3D Edition Resource Updates.'
    },
    {
      title: 'Explore the other route',
      copy: 'Try the bridge or the thornwood trail on your next run.',
      action: 'Route tip',
      details: 'The bridge leads to the Cinder Hound. The thornwood skips that fight and costs 3 health.'
    }
  ];

  const banner = document.querySelector('#house-promo');
  const title = document.querySelector('#promo-title');
  const copy = document.querySelector('#promo-copy');
  const action = document.querySelector('#promo-action');
  const details = document.querySelector('#promo-details');
  const dismiss = document.querySelector('#promo-dismiss');
  let next = 0;
  let dismissed = false;
  let visible = false;

  action.addEventListener('click', () => {
    details.hidden = !details.hidden;
    action.setAttribute('aria-expanded', String(!details.hidden));
  });
  dismiss.addEventListener('click', () => {
    dismissed = true;
    banner.hidden = true;
    const play = document.querySelector('#actions button');
    if (play) play.focus();
  });

  root.WompHouseAds = {
    update(location) {
      const opening = location === 'Lantern Post' && !dismissed;
      if (opening && !visible) {
        const creative = creatives[next];
        next = (next + 1) % creatives.length;
        title.textContent = creative.title;
        copy.textContent = creative.copy;
        action.textContent = creative.action;
        details.textContent = creative.details;
        details.hidden = true;
        action.setAttribute('aria-expanded', 'false');
      }
      visible = opening;
      banner.hidden = !opening;
    }
  };
})(globalThis);
