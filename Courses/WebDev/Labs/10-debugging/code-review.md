## Code Review Exercise

### Issue #1: Accessibility on modal close buttons

Two of the three popup close buttons only show an icon and do not give screen reader users a clear name for the control. WAVE reports this as an empty button problem. The Popularity modal already includes `aria-label` and `title`, but the Origin and Acceptance modals do not.

This matters because assistive technology needs text or an accessible name to describe what the button does. An icon alone is not enough.

Initial code (`index.html`, Origin and Acceptance modals):

```html
<button class="close-popup-button">
  <i class="fa-solid fa-xmark"></i>
</button>
```

Updated code:

```html
<button
  class="close-popup-button"
  title="close popup window"
  aria-label="close popup window"
>
  <i class="fa-solid fa-xmark"></i>
</button>
```

<img src="../images/10-debugging/bug-1.png" height="200" alt="WAVE report showing an empty button on a modal close control">

---

### Issue #2: Submit and reset buttons are outside the form

The Request Info section uses a `<form>` for the input fields, but the submit and reset controls sit in a separate `<div>` below the closing `</form>` tag. Because of that, those buttons are not connected to the form and will not submit or reset the fields when clicked.

We covered form structure in class. Submit and reset controls need to stay inside the same `<form>` element as the inputs they control, or use a `form` attribute that points to the form id.

Initial code:

```html
<form id="RequestInfo" class="content-container form">
  <!-- input fields -->
</form>
<div class="form space-evenly-distributed-row-container form-buttons-container">
  <input class="form-button" type="submit" value="submit" />
  <input class="form-button" type="reset" value="reset" />
</div>
```

Updated code:

```html
<form id="RequestInfo" class="content-container form">
  <!-- input fields -->
  <div class="space-evenly-distributed-row-container form-buttons-container">
    <input class="form-button" type="submit" value="submit" />
    <input class="form-button" type="reset" value="reset" />
  </div>
</form>
```

---

### Issue #3: Cat facts loader breaks after the first fetch

In `index.js`, the `fetchCatFacts` function hides the loading area by replacing the entire class name with `display-none`. That removes the `loading-container` class. On the next reload, `document.querySelector('.loading-container')` no longer finds the element, so the loader logic fails on the second click.

There is also a separate path problem. The loader image uses `../../images/loader.gif`, but that file is not in the sample website folder, so the image never loads even on the first request.

This is a JavaScript and DOM issue from our async and fetch work. The loading state should keep its original class and only toggle visibility.

Initial code:

```javascript
const createLoadingContainer = function () {
  const loadingContainer = document.querySelector('.loading-container');
  const loader = document.createElement('img');
  loader.src = '../../images/loader.gif';
  loadingContainer.append(loader);
};

// inside finally block of fetchCatFacts:
loading.setAttribute('class', 'display-none');
```

Updated code:

```javascript
const createLoadingContainer = function () {
  const loadingContainer = document.querySelector('.loading-container');
  loadingContainer.replaceChildren();
  loadingContainer.classList.remove('display-none');

  const loader = document.createElement('p');
  loader.textContent = 'Loading cat facts...';
  loadingContainer.append(loader);
};

// inside finally block of fetchCatFacts:
loadingContainer.classList.add('display-none');
```

Using visible text for the loading message avoids the broken image path and keeps the markup simple.
