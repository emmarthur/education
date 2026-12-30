const pokemonColors = {
  normal: '#A8A77A',
  fire: '#EE8130',
  water: '#6390F0',
  electric: '#F7D02C',
  grass: '#7AC74C',
  ice: '#96D9D6',
  fighting: '#C22E28',
  poison: '#ea7ce8',
  ground: '#E2BF65',
  flying: '#A98FF3',
  psychic: '#F95587',
  bug: '#A6B91A',
  rock: '#B6A136',
  ghost: '#735797',
  dragon: '#6F35FC',
  dark: '#705746',
  steel: '#B7B7CE',
  fairy: '#D685AD',
};

const loadingContainer = document.querySelector('.loading-container');
const pokemonContainer = document.querySelector('.pokemon-container');
const searchBox = document.querySelector('#search-box');
const searchFeedback = document.querySelector('.search-feedback');

let allPokemonCards = [];

const showLoader = function () {
  loadingContainer.replaceChildren();
  loadingContainer.classList.remove('display-none');

  const loader = document.createElement('img');
  loader.src = '../images/loader.gif';
  loader.alt = 'Loading Pokémon';
  loader.width = 60;
  loader.height = 60;
  loadingContainer.append(loader);
};

const hideLoader = function () {
  loadingContainer.classList.add('display-none');
  loadingContainer.replaceChildren();
};

const createPokemonCard = function (pokemon) {
  const card = document.createElement('article');
  card.classList.add('pokemon-card');
  card.dataset.name = pokemon.name.toLowerCase();
  card.dataset.types = pokemon.types.map((type) => type.name).join(',');

  const image = document.createElement('img');
  image.src =
    pokemon.sprites.other['official-artwork'].front_default ||
    pokemon.sprites.front_default;
  image.alt = pokemon.name;

  const title = document.createElement('h2');
  title.textContent = pokemon.name;

  const typeList = document.createElement('ul');
  typeList.classList.add('type-list');

  pokemon.types.forEach((typeInfo) => {
    const typeItem = document.createElement('li');
    const typeName = typeInfo.type.name;
    typeItem.classList.add('type-badge');
    typeItem.textContent = typeName;
    typeItem.style.backgroundColor =
      pokemonColors[typeName] || pokemonColors.normal;
    typeList.append(typeItem);
  });

  card.append(image, title, typeList);
  return card;
};

const fetchPokemonDetails = async function () {
  showLoader();
  pokemonContainer.replaceChildren();
  searchFeedback.classList.add('display-none');
  allPokemonCards = [];

  try {
    const listResponse = await fetch(
      'https://pokeapi.co/api/v2/pokemon?limit=25',
    );
    const listData = await listResponse.json();

    const pokemonResponses = await Promise.all(
      listData.results.map((pokemon) => fetch(pokemon.url)),
    );
    const pokemonData = await Promise.all(
      pokemonResponses.map((response) => response.json()),
    );

    pokemonData.forEach((pokemon) => {
      const card = createPokemonCard(pokemon);
      allPokemonCards.push(card);
      pokemonContainer.append(card);
    });
  } catch (error) {
    console.error('Error fetching Pokémon:', error);
    searchFeedback.textContent = 'Could not load Pokémon. Try again later.';
    searchFeedback.classList.remove('display-none');
  } finally {
    hideLoader();
  }
};

const filterPokemonCards = function (query) {
  const searchTerm = query.trim().toLowerCase();
  let visibleCount = 0;

  allPokemonCards.forEach((card) => {
    const matchesName = card.dataset.name.includes(searchTerm);
    const matchesType = card.dataset.types.includes(searchTerm);
    const isVisible =
      searchTerm === '' || matchesName || matchesType;

    card.classList.toggle('display-none', !isVisible);
    if (isVisible) {
      visibleCount += 1;
    }
  });

  if (searchTerm !== '' && visibleCount === 0) {
    searchFeedback.textContent = `No Pokémon matched "${query.trim()}".`;
    searchFeedback.classList.remove('display-none');
  } else {
    searchFeedback.classList.add('display-none');
  }
};

searchBox.addEventListener('input', (event) => {
  filterPokemonCards(event.target.value);
});

fetchPokemonDetails();
