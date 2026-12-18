import React from 'react';
import { createRoot } from 'react-dom/client';
import App from './App.jsx';
import { installWebAdblock } from './lib/adblock.js';
import './styles.css';

installWebAdblock();

createRoot(document.getElementById('root')).render(<React.StrictMode><App /></React.StrictMode>);