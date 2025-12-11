const express = require('express');
const cors = require('cors');
const bodyParser = require('body-parser');

const app = express();
app.use(cors());
app.use(bodyParser.json());

// TODO: Echte Wallet-Logik integrieren. Aktuell nur Stub-Antworten.
app.post('/agent/credentials/import', (req, res) => res.send('ok'));
app.post('/aggregator/credentials', (req, res) => res.send('ok'));
app.post('/aggregator/presentations', (req, res) => res.json({ stub: true }));
app.post('/tso/presentations/verify', (req, res) => res.send('valid'));

//Test Jonas Landing Page 8080
app.get('/', (req, res) => res.send('API up'));


const port = 8080;
app.listen(port, () => console.log(`API listening on ${port}`));
