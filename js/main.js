// Небольшой общий скрипт для всех страниц.
// Здесь нет библиотек: только ссылки, меню, подсказка для соцсетей, лайтбокс и год.

(function () {
  "use strict";

  var links = window.NAAR_LINKS || {};

  /* ---------- 1. Ссылки из config.js ---------- */

  document.querySelectorAll("[data-link]").forEach(function (element) {
    var key = element.getAttribute("data-link");
    var url = links[key];

    if (url) {
      element.href = url;
      element.target = "_blank";
      element.rel = "noopener";
    } else if (element.hasAttribute("data-social")) {
      // Ссылка для соцсети не заполнена — показываем кнопку неактивной.
      element.classList.add("is-disabled");
      element.setAttribute("aria-disabled", "true");
    }
  });

  /* ---------- 2. Мобильное меню ---------- */

  var header = document.querySelector(".site-header");
  var menuButton = document.querySelector(".menu-btn");

  if (header && menuButton) {
    function closeMenu() {
      header.classList.remove("menu-open");
      menuButton.setAttribute("aria-expanded", "false");
    }

    menuButton.addEventListener("click", function () {
      var isOpen = header.classList.toggle("menu-open");
      menuButton.setAttribute("aria-expanded", String(isOpen));
    });

    header.querySelectorAll(".nav a").forEach(function (link) {
      link.addEventListener("click", closeMenu);
    });

    document.addEventListener("click", function (event) {
      if (!header.contains(event.target)) closeMenu();
    });

    document.addEventListener("keydown", function (event) {
      if (event.key === "Escape") closeMenu();
    });
  }

  /* ---------- 3. Подсказка для соцсетей без ссылки ---------- */

  var profileCard = document.querySelector("[data-profile-card]");
  var note = document.querySelector(".social-note");
  var defaultNote = note ? note.textContent : "";

  if (profileCard && note) {
    document.querySelectorAll("[data-social]").forEach(function (button) {
      button.addEventListener("click", function (event) {
        var name = button.getAttribute("data-social");

        // Ссылка ещё не добавлена в config.js — не уводим на пустую страницу.
        if (!links[name]) {
          event.preventDefault();
          var label = button.getAttribute("data-label") || name;
          note.textContent = "Ссылка на " + label + " пока не добавлена. Она появится позже.";
        }
      });
    });

    profileCard.addEventListener("mouseleave", function () {
      note.textContent = defaultNote;
    });
  }

  /* ---------- 4. Пасхалка: C, U, M меняют аватар на приватный ---------- */

  var avatar = document.querySelector(".avatar[data-private]");

  if (avatar) {
    var normalSrc = avatar.getAttribute("src");
    var privateSrc = avatar.getAttribute("data-private");
    var normalAlt = avatar.getAttribute("alt");
    var secret = ["KeyC", "KeyU", "KeyM"];
    var step = 0;
    var isPrivate = false;

    // Заранее загружаем приватную картинку, чтобы она появилась без задержки.
    new Image().src = privateSrc;

    document.addEventListener("keydown", function (event) {
      // Не мешаем сочетаниям вроде Ctrl+C и не срабатываем при вводе текста.
      if (event.ctrlKey || event.altKey || event.metaKey) return;

      var target = event.target;
      if (target && (target.tagName === "INPUT" || target.tagName === "TEXTAREA" || target.tagName === "SELECT" || target.isContentEditable)) return;

      // event.code — это физическая клавиша, поэтому русская раскладка не мешает.
      if (event.code === secret[step]) {
        step++;

        if (step === secret.length) {
          step = 0;
          isPrivate = !isPrivate;
          avatar.src = isPrivate ? privateSrc : normalSrc;
          avatar.alt = isPrivate ? "Приватный аватар Hosiko Ouma" : normalAlt;
          avatar.classList.toggle("is-private", isPrivate);
        }
      } else {
        // Нажали не ту клавишу — начинаем сначала.
        // Если это C, считаем её началом новой попытки.
        step = event.code === secret[0] ? 1 : 0;
      }
    });
  }

  /* ---------- 5. Лайтбокс в галерее ---------- */

  var lightbox = document.querySelector("#lightbox");

  if (lightbox) {
    var lightboxImage = lightbox.querySelector("#lightboxImage");
    var lightboxCaption = lightbox.querySelector("#lightboxCaption");
    var closeButton = lightbox.querySelector(".lightbox-close");

    document.querySelectorAll("[data-full]").forEach(function (button) {
      button.addEventListener("click", function () {
        lightboxImage.src = button.getAttribute("data-full");
        lightboxImage.alt = button.getAttribute("data-alt") || "";
        lightboxCaption.textContent = button.getAttribute("data-caption") || "";
        lightbox.showModal();
      });
    });

    closeButton.addEventListener("click", function () {
      lightbox.close();
    });

    lightbox.addEventListener("click", function (event) {
      if (event.target === lightbox) lightbox.close();
    });
  }

  /* ---------- 6. Год в подвале ---------- */

  document.querySelectorAll("[data-year]").forEach(function (element) {
    element.textContent = new Date().getFullYear();
  });
})();
