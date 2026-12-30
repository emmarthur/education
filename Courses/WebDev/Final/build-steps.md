# Build Steps: How the Final Project Was Tailored to the Instructions

This document lists the small steps taken to match `FinalProjectInstr` (deployment steps skipped for now).

## Step 1: Read the official requirements

I extracted the instructions from `FinalProjectInstr` and listed every required section, technology rule, and grading check.

## Step 2: Match the required page sections

The instructions require a navbar plus About, Previous Work, Projects, and Contact on a one page site.

- Renamed and reordered navbar links to: Home, About, Previous Work, Projects, Contact.
- Removed the old standalone Skills section and moved skill related content into Previous Work and About.

## Step 3: About section with photo

The instructions allow a photo in About (like the hello exercise).

- Moved the portrait image into the About section.
- Wrote a short professional introduction focused on work and education.

## Step 4: Previous Work section

The instructions ask for previous work experience or, if needed, courses and skills.

- Added a new `#previous-work` section.
- Listed BlackRock roles and education in a Bootstrap accordion (not used in our lab notebook).

## Step 5: Projects section (not course homework)

The instructions require 2 to 3 outside projects with name, description, and GitHub and/or deployed links. Course homework cannot be listed.

- Kept three outside projects: Retail Impact Simulator, StainCheck, Web Security Exploitation Suite.
- Removed lab notebook links and course exercise cards.
- Each project card shows title, description, and a GitHub button (deployed link button appears when a URL is provided).

## Step 6: Bootstrap elements we had not used in class

The instructions require going beyond lab work, such as a carousel or accordion.

- Added a Bootstrap accordion in Previous Work.
- Added a Bootstrap carousel in Projects (slides are filled by JavaScript).

## Step 7: Contact form (reused class patterns)

The instructions require a contact form styled like the rest of the site, reusing a form from class.

- Kept labeled fields, fieldset, and Bootstrap form classes.
- Matched patterns from our HTML form exercises (`label for`, `id`, `name`).

## Step 8: One main CSS file

- Kept all custom styling in `css/styles.css` for consistent site wide styles.
- Used CSS variables, flexbox, and a media query for mobile layout.

## Step 9: JavaScript interactivity (30+ lines)

The instructions require meaningful JavaScript interactivity.

- `js/main.js` builds project cards and carousel slides from an array.
- Validates the contact form (name length, email format, message length).
- Shows a success message after valid submit using `preventDefault`.
- Updates active navbar state when section hash changes.

## Step 10: jQuery file

jQuery is allowed in this course project.

- Kept `js/jquery-interactions.js` for hover effects on cards and a short section highlight on nav click.

## Step 11: Accessibility and formatting checks

- Form fields use matching `label` and `id` values for WAVE.
- Skip link, semantic landmarks, and alt text are included.
- Run Prettier before submission.

## Step 12: README update

- Updated `README.md` with run instructions, folder structure, and outside resources.
- Left deployed URL as a placeholder until GitHub Pages is done.

## What is still your responsibility

1. Replace placeholder GitHub and deployed URLs with your real project links.
2. Run WAVE and fix any remaining alerts.
3. Deploy to GitHub Pages (not done in this step).
4. Write your journal and record your presentation video.
5. Make at least six meaningful commits with clear messages.
