/**
 * Final Project - jQuery interactions
 * Module 08 patterns: $(document).ready, .on(), .addClass(), .find()
 */

$(document).ready(function () {
  // Add a smooth hover effect to project cards built by main.js
  $("#project-cards")
    .on("mouseenter", ".card", function () {
      $(this).addClass("project-card-highlight shadow");
    })
    .on("mouseleave", ".card", function () {
      $(this).removeClass("project-card-highlight shadow");
    });

  // When a navbar link is clicked, briefly highlight the target section
  $(".site-navbar .nav-link").on("click", function () {
    const targetId = $(this).attr("href");

    if (!targetId || !targetId.startsWith("#")) {
      return;
    }

    const $section = $(targetId);

    if ($section.length) {
      $section.css("outline", "3px solid #ffa500");
      window.setTimeout(function () {
        $section.css("outline", "");
      }, 1200);
    }
  });

  console.log("jQuery interactions loaded for final project.");
});
