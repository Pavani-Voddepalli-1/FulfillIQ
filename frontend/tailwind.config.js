/** @type {import('tailwindcss').Config} */
export default {
  content: ['./index.html', './src/**/*.{js,jsx}'],
  theme: {
    extend: {
      fontFamily: {
        serif: ['"Times New Roman"', 'Times', 'Georgia', 'serif'],
        sans: ['"Times New Roman"', 'Times', 'Georgia', 'serif'],
      },
      colors: {
        ivory: '#FAF8F4',
        paper: '#FFFFFF',
        cream: '#F4F1EA',
        parchment: '#EFEAE0',
        sand: '#E6E0D6',
        divider: '#D7CFC2',
        ink: {
          DEFAULT: '#1F2933',
          secondary: '#52606D',
          muted: '#7B8794',
        },
        steel: {
          DEFAULT: '#2C5270',
          dark: '#224159',
          soft: '#EDF2F6',
        },
        teal: {
          DEFAULT: '#2F6F6B',
          dark: '#245855',
          soft: '#EBF3F2',
        },
        botanical: {
          DEFAULT: '#3D6B52',
          soft: '#EDF4EF',
        },
        ochre: {
          DEFAULT: '#9A6B2F',
          soft: '#FBF4E8',
        },
        burgundy: {
          DEFAULT: '#9B3B3B',
          soft: '#F9ECEC',
        },
      },
      boxShadow: {
        paper: '0 1px 2px rgba(31, 41, 51, 0.04), 0 4px 12px rgba(31, 41, 51, 0.03)',
        elevated: '0 8px 30px rgba(31, 41, 51, 0.08), 0 1px 3px rgba(31, 41, 51, 0.05)',
      },
      keyframes: {
        fadeUp: {
          '0%': { opacity: '0', transform: 'translateY(10px)' },
          '100%': { opacity: '1', transform: 'translateY(0)' },
        },
        fadeIn: {
          '0%': { opacity: '0' },
          '100%': { opacity: '1' },
        },
        drawerIn: {
          '0%': { opacity: '0', transform: 'translateX(20px)' },
          '100%': { opacity: '1', transform: 'translateX(0)' },
        },
        modalIn: {
          '0%': { opacity: '0', transform: 'translateY(8px) scale(0.985)' },
          '100%': { opacity: '1', transform: 'translateY(0) scale(1)' },
        },
        shimmer: {
          '0%': { backgroundPosition: '-200% 0' },
          '100%': { backgroundPosition: '200% 0' },
        },
      },
      animation: {
        'fade-up': 'fadeUp 280ms cubic-bezier(0.22, 1, 0.36, 1) both',
        'fade-in': 'fadeIn 200ms ease-out both',
        'drawer-in': 'drawerIn 260ms cubic-bezier(0.22, 1, 0.36, 1) both',
        'modal-in': 'modalIn 220ms cubic-bezier(0.22, 1, 0.36, 1) both',
        shimmer: 'shimmer 1.6s ease-in-out infinite',
      },
    },
  },
  plugins: [],
};
