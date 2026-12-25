// Pages work without this file. It only saves some taps.
document.querySelectorAll('form[data-auto]').forEach(form => form.addEventListener('change', () => form.requestSubmit()));
document.querySelectorAll('form[data-ask]').forEach(form => form.addEventListener('submit', event => {
  if (!confirm(form.dataset.ask)) event.preventDefault();
}));
document.querySelectorAll('[data-demo]').forEach(button => button.addEventListener('click', () => {
  const form = document.querySelector('#signin');
  form.username.value = button.dataset.demo;
  form.password.value = button.parentElement.dataset.password;
  form.requestSubmit();
}));
document.querySelector('nav [aria-current=page]')?.scrollIntoView({block: 'nearest', inline: 'center'});
