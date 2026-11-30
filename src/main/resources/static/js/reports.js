document.querySelectorAll("[data-report-form]").forEach((form) => {
  form.addEventListener("submit", () => {
    const button = form.querySelector("[data-report-submit]");
    const loading = form.querySelector("[data-report-loading]");
    form.setAttribute("aria-busy", "true");
    if (button) {
      button.disabled = true;
      button.textContent = "Consultando…";
    }
    if (loading) loading.hidden = false;
  });
});
