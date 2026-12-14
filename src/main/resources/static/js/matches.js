/** The list of matches on index.html. */
import { apiGet, showError } from './api.js';

const STATUS_LABELS = {
  DRAFT: 'Подготовка',
  ACTIVE: 'Анализ',
  FINALIZED: 'Приключен',
};

const message = document.querySelector('#message');
const matchRows = document.querySelector('#matches');
const emptyNote = document.querySelector('#matches-empty');

loadMatches();

async function loadMatches() {
  try {
    renderMatches(await apiGet('/api/matches'));
  } catch (error) {
    showError(message, error);
  }
}

function renderMatches(matches) {
  matchRows.replaceChildren(...matches.map(matchRow));
  emptyNote.hidden = matches.length > 0;
}

function matchRow(match) {
  const row = document.createElement('tr');
  row.append(
    cell(formatDate(match.matchDate)),
    cell(match.homeTeam.name),
    cell(match.awayTeam.name),
    cell(match.videoName ?? '—'),
    statusCell(match.status),
  );
  return row;
}

function cell(text) {
  const td = document.createElement('td');
  td.textContent = text;
  return td;
}

function statusCell(status) {
  const badge = document.createElement('span');
  badge.className = `badge badge-${status.toLowerCase()}`;
  badge.textContent = STATUS_LABELS[status] ?? status;
  const td = document.createElement('td');
  td.append(badge);
  return td;
}

/** "2026-12-12" -> "12.12.2026", without Date, so the time zone cannot shift the day. */
function formatDate(isoDate) {
  const [year, month, day] = isoDate.split('-');
  return `${day}.${month}.${year}`;
}
