import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import App from './App'
// Fonts are bundled with the page, so nothing is fetched from a font service.
import '@fontsource-variable/fredoka'
import '@fontsource-variable/nunito'
import './styles.css'

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <App />
  </StrictMode>,
)
