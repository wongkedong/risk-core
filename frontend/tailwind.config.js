/** @type {import('tailwindcss').Config} */
export default {
  content: ['./index.html', './src/**/*.{vue,ts}'],
  theme: {
    extend: {
      colors: {
        canvas: '#F5F7FA',
        surface: '#FFFFFF',
        primary: '#1D4ED8',
        ink: '#1E293B',
        line: '#E2E8F0',
      },
    },
  },
  plugins: [],
};
