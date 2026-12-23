import React from 'react';
import { createRoot } from 'react-dom/client';
import { BrowserRouter } from 'react-router-dom';
import { MotionConfig } from 'motion/react';
import App from './App.jsx';
import '@fontsource-variable/anek-latin/wdth.css';
import '@fontsource-variable/playfair-display/wght.css';
import './styles/tokens.css';
import './styles/global.css';

// Put the saved theme on before the first paint, so a dark page never starts light.
try {
  document.documentElement.dataset.theme ||= localStorage.getItem('ga-theme') === 'dark' ? 'dark' : 'light';
} catch {}

createRoot(document.getElementById('root')).render(
  <React.StrictMode><MotionConfig reducedMotion="user"><BrowserRouter><App /></BrowserRouter></MotionConfig></React.StrictMode>
);
