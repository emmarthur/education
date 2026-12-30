/**
 * Final Project - main JavaScript file
 * Interactivity: dynamic projects, carousel slides, form validation, nav state
 */

const projects = [
  {
    title: "Retail Impact Simulator",
    description:
      "Cloud native microservices application on GCP Cloud Run with external API integrations and multi agent orchestration.",
    image: "https://picsum.photos/seed/retailimpact/900/400",
    github: "https://github.com/emmarthur",
    deployed: "",
  },
  {
    title: "StainCheck Mobile App",
    description:
      "Cross platform mobile application built with Expo and React Native for stain and surface analysis workflows.",
    image: "https://picsum.photos/seed/staincheck/900/400",
    github: "https://github.com/emmarthur",
    deployed: "",
  },
  {
    title: "Web Security Exploitation Suite",
    description:
      "Python scripts for web cache deception attack labs and security testing practice.",
    image: "https://picsum.photos/seed/websecurity/900/400",
    github: "https://github.com/emmarthur",
    deployed: "",
  },
];

const projectContainer = document.querySelector("#project-cards");
const carouselInner = document.querySelector("#carousel-inner");
const navLinks = document.querySelectorAll(".site-navbar .nav-link");
const contactForm = document.querySelector("#contact-form");
const formFeedback = document.querySelector("#form-feedback");

function createProjectCard(project) {
  const col = document.createElement("div");
  col.className = "col";

  const deployedLink = project.deployed
    ? `<a href="${project.deployed}" class="btn btn-outline-primary btn-sm" target="_blank" rel="noreferrer">Live site</a>`
    : "";

  col.innerHTML = `
    <article class="card h-100 shadow-sm">
      <img src="${project.image}" class="card-img-top" alt="${project.title} preview" />
      <div class="card-body d-flex flex-column">
        <h3 class="card-title h5">${project.title}</h3>
        <p class="card-text text-muted small flex-grow-1">${project.description}</p>
        <div class="d-flex flex-wrap gap-2 mt-2">
          <a href="${project.github}" class="btn btn-primary btn-sm" target="_blank" rel="noreferrer">GitHub</a>
          ${deployedLink}
        </div>
      </div>
    </article>
  `;

  return col;
}

function createCarouselSlide(project, index) {
  const slide = document.createElement("div");
  slide.className = `carousel-item${index === 0 ? " active" : ""}`;

  slide.innerHTML = `
    <img src="${project.image}" class="d-block w-100 carousel-image" alt="${project.title}" />
    <div class="carousel-caption d-none d-md-block carousel-caption-custom">
      <h3>${project.title}</h3>
      <p>${project.description}</p>
    </div>
  `;

  return slide;
}

function renderProjects() {
  projectContainer.innerHTML = "";
  carouselInner.innerHTML = "";

  projects.forEach((project, index) => {
    projectContainer.appendChild(createProjectCard(project));
    carouselInner.appendChild(createCarouselSlide(project, index));
  });
}

function updateNavHighlight() {
  const currentHash = window.location.hash || "#home";

  navLinks.forEach((link) => {
    const isActive = link.getAttribute("href") === currentHash;
    link.classList.toggle("active", isActive);
    if (isActive) {
      link.setAttribute("aria-current", "page");
    } else {
      link.removeAttribute("aria-current");
    }
  });
}

function isValidEmail(value) {
  return /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(value);
}

function showFieldError(fieldId, errorId, message) {
  const field = document.querySelector(fieldId);
  const error = document.querySelector(errorId);
  field.classList.add("is-invalid");
  error.textContent = message;
}

function clearFieldErrors() {
  contactForm.querySelectorAll(".form-control").forEach((field) => {
    field.classList.remove("is-invalid");
  });
  ["#name-error", "#email-error", "#message-error"].forEach((id) => {
    const error = document.querySelector(id);
    if (error) {
      error.textContent = "";
    }
  });
}

function validateContactForm() {
  clearFieldErrors();

  const name = document.querySelector("#contact-name").value.trim();
  const email = document.querySelector("#contact-email").value.trim();
  const message = document.querySelector("#contact-message").value.trim();
  let isValid = true;

  if (name.length < 2) {
    showFieldError(
      "#contact-name",
      "#name-error",
      "Please enter your full name.",
    );
    isValid = false;
  }

  if (!isValidEmail(email)) {
    showFieldError(
      "#contact-email",
      "#email-error",
      "Please enter a valid email address.",
    );
    isValid = false;
  }

  if (message.length < 10) {
    showFieldError(
      "#contact-message",
      "#message-error",
      "Please enter a message with at least 10 characters.",
    );
    isValid = false;
  }

  return isValid;
}

function handleContactSubmit(event) {
  event.preventDefault();

  if (!validateContactForm()) {
    formFeedback.hidden = true;
    return;
  }

  const formData = new FormData(contactForm);
  const name = formData.get("fullname");
  const email = formData.get("email");
  const reason = formData.get("reason");

  formFeedback.hidden = false;
  formFeedback.textContent = `Thank you, ${name}. Your ${reason} message was received at ${email}. This demo form does not send email yet.`;

  contactForm.reset();
  clearFieldErrors();
}

navLinks.forEach((link) => {
  link.addEventListener("click", () => {
    window.setTimeout(updateNavHighlight, 0);
  });
});

window.addEventListener("hashchange", updateNavHighlight);

if (contactForm) {
  contactForm.addEventListener("submit", handleContactSubmit);
}

renderProjects();
updateNavHighlight();
